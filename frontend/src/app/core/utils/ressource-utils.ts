import { RessourceReponse } from '../models/api.models';

export type CategorieRessource = 'OUVRIER' | 'TRACTEUR' | 'BENNE' | 'EQUIPEMENT';

export const LIBELLES_CATEGORIE: Record<CategorieRessource, string> = {
  OUVRIER: 'Ouvriers',
  TRACTEUR: 'Tracteurs',
  BENNE: 'Bennes',
  EQUIPEMENT: 'Équipements',
};

export function categorie(r: RessourceReponse): CategorieRessource {
  if (r.typeRessource === 'OUVRIER') return 'OUVRIER';
  return (r.typeMateriel as CategorieRessource) || 'EQUIPEMENT';
}

/** "Ali Ben Salah", "Tracteur TR-001", "Benne BN-001", "Peigne vibreur EQ-001". */
export function nomRessource(r: RessourceReponse): string {
  switch (categorie(r)) {
    case 'OUVRIER':
      return [r.prenom, r.nom].filter(Boolean).join(' ') || r.reference;
    case 'TRACTEUR':
      return `Tracteur ${r.reference}`;
    case 'BENNE':
      return `Benne ${r.reference}`;
    default:
      return `${r.type || 'Équipement'} ${r.reference}`;
  }
}

/** The second line: role, plate, capacity or reference. */
export function detailRessource(r: RessourceReponse): string {
  switch (categorie(r)) {
    case 'OUVRIER':
      return [r.role, r.reference].filter(Boolean).join(' · ');
    case 'TRACTEUR':
      return r.immatriculation || '';
    case 'BENNE':
      return r.capacite != null ? `${r.capacite} kg` : '';
    default:
      return '';
  }
}

/** Out of service (RL11): ouvrier off work or matériel in maintenance. */
export function estHorsService(r: RessourceReponse): boolean {
  return r.typeRessource === 'OUVRIER' ? r.disponibilite === false : r.statutRessource === 'EN_MAINTENANCE';
}

/** yyyy-MM-dd in the user's time zone, shifted by n days. */
export function dateLocale(d: Date, decalageJours = 0): string {
  const x = new Date(d);
  x.setDate(x.getDate() + decalageJours);
  return `${x.getFullYear()}-${String(x.getMonth() + 1).padStart(2, '0')}-${String(x.getDate()).padStart(2, '0')}`;
}
