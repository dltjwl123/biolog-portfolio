import { apiRequest } from "./client";

export interface TaxonResponse {
  taxonId: number;
  koreanName: string | null;
  englishName: string | null;
  scientificName: string;
  speciesName: string;
}

interface TaxonAutocompleteResponse {
  results: TaxonResponse[];
}

export async function autocompleteTaxa(query: string): Promise<TaxonResponse[]> {
  const parameters = new URLSearchParams({ q: query });
  const response = await apiRequest<TaxonAutocompleteResponse>(
    `/api/taxa/autocomplete?${parameters.toString()}`,
    {
      label: "autocomplete-taxa",
      logResponseBody: false,
    },
  );
  return response.results;
}
