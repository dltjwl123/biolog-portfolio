import * as ImagePicker from "expo-image-picker";

const MAX_PROFILE_PHOTO_SIZE_BYTES = 5 * 1024 * 1024;

export class ProfilePhotoSelectionError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "ProfilePhotoSelectionError";
  }
}

export async function selectProfilePhoto(): Promise<string | null> {
  try {
    const permission = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!permission.granted) {
      throw new ProfilePhotoSelectionError(
        "프로필 사진을 선택하려면 사진 접근 권한이 필요합니다.",
      );
    }

    const result = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ["images"],
      allowsEditing: true,
      quality: 0.9,
    });
    if (result.canceled) {
      return null;
    }
    const selectedPhoto = result.assets[0];
    if (
      selectedPhoto.fileSize &&
      selectedPhoto.fileSize > MAX_PROFILE_PHOTO_SIZE_BYTES
    ) {
      throw new ProfilePhotoSelectionError(
        "프로필 사진은 5MB 이하로 선택해주세요.",
      );
    }
    return selectedPhoto.uri;
  } catch (error: unknown) {
    if (error instanceof ProfilePhotoSelectionError) {
      throw error;
    }
    throw new ProfilePhotoSelectionError(
      "사진을 불러오지 못했습니다. 잠시 후 다시 시도해주세요.",
    );
  }
}
