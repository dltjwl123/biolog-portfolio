export interface SpeciesNames {
  koreanName: string | null;
  englishName: string | null;
  scientificName: string;
  speciesName: string;
}

export function shouldShowScientificName(
  names: Pick<SpeciesNames, "scientificName" | "speciesName">,
): boolean {
  return names.speciesName.trim().toLocaleLowerCase() !==
    names.scientificName.trim().toLocaleLowerCase();
}
