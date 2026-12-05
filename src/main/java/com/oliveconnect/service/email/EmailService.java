package com.oliveconnect.service.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sends the two emails of the account flows: the 6-digit code that confirms a
 * registration request's email, and the invitation link an Administrateur's
 * new account uses to choose its own password.
 *
 * Each email is multipart/alternative: an HTML version styled like the Angular
 * app (templates in resources/templates/email, layout.html + one content file
 * per email) and a plain-text version for clients that don't show HTML.
 * Template placeholders are {{name}}; every value is HTML-escaped before it is
 * inserted, so a user's first name can't inject markup into the email.
 *
 * A failed send is logged, not thrown: the request/account is already saved,
 * and both flows have a "resend" action, so a temporarily unreachable SMTP
 * server must not turn a valid registration into a 500.
 *
 * app.mail.journaliser-contenu (dev only, see application-dev.yml) also logs
 * the email's text, so the code/link can be found in the console when no
 * SMTP server (Mailpit) is running. Never enable it in production: it writes
 * secrets to the logs.
 */
@Slf4j
@Service
public class EmailService {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(\\w+)}}");

    private static final Map<String, String> LIBELLES_ROLES = Map.of(
            "AGRICULTEUR", "Agriculteur",
            "CHEF_EQUIPE", "Chef d'équipe",
            "RESPONSABLE_COLLECTE", "Responsable collecte",
            "RESPONSABLE_LOGISTIQUE", "Responsable logistique",
            "RESPONSABLE_PRESSOIR", "Responsable pressoir",
            "ADMINISTRATEUR", "Administrateur");

    private final JavaMailSender mailSender;
    private final String expediteur;
    private final String frontendUrl;
    private final boolean journaliserContenu;

    private final String gabaritLayout = chargerGabarit("layout.html");
    private final String gabaritCodeVerification = chargerGabarit("code-verification.html");
    private final String gabaritInvitation = chargerGabarit("invitation.html");

    public EmailService(JavaMailSender mailSender,
                        @Value("${app.mail.from:OliveConnect <no-reply@oliveconnect.tn>}") String expediteur,
                        @Value("${app.frontend-url:http://localhost:4200}") String frontendUrl,
                        @Value("${app.mail.journaliser-contenu:false}") boolean journaliserContenu) {
        this.mailSender = mailSender;
        this.expediteur = expediteur;
        this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
        this.journaliserContenu = journaliserContenu;
    }

    public void envoyerCodeVerification(String email, String prenom, String code, long validiteMinutes) {
        String texte = """
                Bonjour %s,

                Voici votre code de vérification OliveConnect :

                    %s

                Saisissez-le sur la page d'inscription pour confirmer votre adresse email.
                Ce code est valable %d minutes.

                Si vous n'avez pas demandé d'inscription, ignorez simplement ce message.
                """.formatted(prenom, code, validiteMinutes);
        String contenu = remplir(gabaritCodeVerification, Map.of(
                "prenom", prenom,
                "code", code,
                "validite", String.valueOf(validiteMinutes)));
        String html = mettreEnPage("Votre code de vérification",
                "Votre code OliveConnect : " + code + " (valable " + validiteMinutes + " minutes)", contenu);
        envoyer(email, "OliveConnect - Votre code de vérification : " + code, texte, html);
    }

    public void envoyerInvitation(String email, String prenom, String role, String jeton, long validiteHeures) {
        String lien = frontendUrl + "/activer-compte?token=" + jeton;
        String libelleRole = LIBELLES_ROLES.getOrDefault(role, role);
        String texte = """
                Bonjour %s,

                Un administrateur OliveConnect vous a créé un compte (%s).

                Pour l'activer, choisissez votre mot de passe en ouvrant ce lien :

                    %s

                Ce lien est valable %d heures et ne peut servir qu'une seule fois.
                S'il a expiré, demandez à l'administrateur de vous en renvoyer un.
                """.formatted(prenom, libelleRole, lien, validiteHeures);
        String contenu = remplir(gabaritInvitation, Map.of(
                "prenom", prenom,
                "role", libelleRole,
                "lien", lien,
                "validite", String.valueOf(validiteHeures)));
        String html = mettreEnPage("Activez votre compte",
                "Votre compte " + libelleRole + " vous attend : choisissez votre mot de passe.", contenu);
        envoyer(email, "OliveConnect - Activez votre compte", texte, html);
    }

    private void envoyer(String destinataire, String sujet, String texte, String html) {
        if (journaliserContenu) {
            log.info("[DEV] Email pour {} -- {}\n{}", destinataire, sujet, texte);
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(expediteur);
            helper.setTo(destinataire);
            helper.setSubject(sujet);
            helper.setText(texte, html);
            mailSender.send(message);
        } catch (MailException | MessagingException e) {
            log.warn("Échec de l'envoi de l'email \"{}\" à {} : {}", sujet, destinataire, e.getMessage());
        }
    }

    /** Wraps an email's (already filled) content in the shared layout. */
    private String mettreEnPage(String titre, String preheader, String contenuHtml) {
        String page = remplir(gabaritLayout, Map.of(
                "titre", titre,
                "preheader", preheader,
                "annee", String.valueOf(Year.now().getValue())));
        // Inserted last and not escaped: it is our own template, filled above with escaped values.
        return page.replace("{{contenu}}", contenuHtml);
    }

    /**
     * Replaces each {{name}} with its HTML-escaped value in a single pass, so a
     * value that itself contains "{{...}}" is never substituted again.
     * Unknown placeholders are left as they are.
     */
    private static String remplir(String gabarit, Map<String, String> valeurs) {
        Matcher m = PLACEHOLDER.matcher(gabarit);
        StringBuilder sortie = new StringBuilder();
        while (m.find()) {
            String valeur = valeurs.get(m.group(1));
            String remplacement = valeur == null ? m.group() : HtmlUtils.htmlEscape(valeur, StandardCharsets.UTF_8.name());
            m.appendReplacement(sortie, Matcher.quoteReplacement(remplacement));
        }
        m.appendTail(sortie);
        return sortie.toString();
    }

    private static String chargerGabarit(String nom) {
        try {
            return new ClassPathResource("templates/email/" + nom).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Gabarit d'email introuvable : templates/email/" + nom, e);
        }
    }
}
