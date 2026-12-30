import * as SecureStore from "expo-secure-store";

const REMEMBERED_EMAIL_KEY = "biolog.rememberedEmail";

export async function loadRememberedEmail(): Promise<string | null> {
  try {
    return await SecureStore.getItemAsync(REMEMBERED_EMAIL_KEY);
  } catch {
    return null;
  }
}

export async function saveRememberedEmail(email: string): Promise<void> {
  await SecureStore.setItemAsync(REMEMBERED_EMAIL_KEY, email);
}

export async function deleteRememberedEmail(): Promise<void> {
  await SecureStore.deleteItemAsync(REMEMBERED_EMAIL_KEY);
}
