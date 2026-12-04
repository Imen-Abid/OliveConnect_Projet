package com.oliveconnect.service.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Sends the two emails of the account flows: the 6-digit code that confirms a
 * registration request's email, and the invitation link an Administrateur's
 * new account uses to choose its own password.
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

    private final JavaMailSender mailSender;
    private final String expediteur;
    private final String frontendUrl;
    private final boolean journaliserContenu;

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
        envoyer(email, "OliveConnect - Votre code de vérification : " + code, texte);
    }

    public void envoyerInvitation(String email, String prenom, String role, String jeton, long validiteHeures) {
        String lien = frontendUrl + "/activer-compte?token=" + jeton;
        String texte = """
                Bonjour %s,

                Un administrateur OliveConnect vous a créé un compte (%s).

                Pour l'activer, choisissez votre mot de passe en ouvrant ce lien :

                    %s

                Ce lien est valable %d heures et ne peut servir qu'une seule fois.
                S'il a expiré, demandez à l'administrateur de vous en renvoyer un.
                """.formatted(prenom, role, lien, validiteHeures);
        envoyer(email, "OliveConnect - Activez votre compte", texte);
    }

    private void envoyer(String destinataire, String sujet, String texte) {
        if (journaliserContenu) {
            log.info("[DEV] Email pour {} -- {}\n{}", destinataire, sujet, texte);
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(expediteur);
        message.setTo(destinataire);
        message.setSubject(sujet);
        message.setText(texte);
        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("Échec de l'envoi de l'email \"{}\" à {} : {}", sujet, destinataire, e.getMessage());
        }
    }
}
