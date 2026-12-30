export const PLANT_ORGAN_OPTIONS = [
  { label: "자동", thumbnailLabel: "자동", value: "auto" },
  { label: "잎", thumbnailLabel: "잎", value: "leaf" },
  { label: "꽃", thumbnailLabel: "꽃", value: "flower" },
  { label: "열매", thumbnailLabel: "열매", value: "fruit" },
  { label: "나무껍질", thumbnailLabel: "껍질", value: "bark" },
] as const;

export type PlantOrgan = (typeof PLANT_ORGAN_OPTIONS)[number]["value"];
export type PlantOrganLabelKind = "label" | "thumbnailLabel";

export function getPlantOrganLabel(
  organ: PlantOrgan,
  kind: PlantOrganLabelKind = "label",
): string {
  return (
    PLANT_ORGAN_OPTIONS.find((option) => option.value === organ)?.[kind] ??
    PLANT_ORGAN_OPTIONS[0][kind]
  );
}
