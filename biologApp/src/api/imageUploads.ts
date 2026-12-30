import { File } from "expo-file-system";
import { fetch as expoFetch } from "expo/fetch";
import { ImageManipulator, SaveFormat, type ImageManipulatorContext, type ImageRef } from "expo-image-manipulator";

import { ApiError, apiRequest } from "@/api/client";

type UploadPurpose = "PROFILE" | "IDENTIFICATION";
interface PreparedPhoto { file: File; originalBytes: number }
interface UploadTarget { index: number; uploadUrl: string; headers: Record<string, string[]> }
interface UploadSession { uploadSessionId: string; files: UploadTarget[] }

class PhotoPreparationError extends ApiError {
  constructor(readonly stage: string, readonly originalError: unknown) {
    super("사진을 처리하지 못했어요. 다른 사진으로 다시 시도해주세요.");
    this.name = "PhotoPreparationError";
  }
}

async function preparePhoto(uri: string, profile: boolean): Promise<PreparedPhoto[]> {
  const source: File = new File(uri);
  const contexts: ImageManipulatorContext[] = [];
  const refs: ImageRef[] = [];
  const files: PreparedPhoto[] = [];
  let stage: string = "사진 읽기";
  try {
    const context: ImageManipulatorContext = ImageManipulator.manipulate(uri);
    contexts.push(context);
    // Native decoding normalizes orientation. Use the rendered dimensions for the crop.
    const original: ImageRef = await context.renderAsync();
    refs.push(original);
    stage = "사진 자르기·크기 조정";
    if (profile) {
      const side: number = Math.min(original.width, original.height);
      context.crop({ originX: Math.floor((original.width - side) / 2), originY: Math.floor((original.height - side) / 2), width: side, height: side });
      const target: number = Math.min(512, side);
      context.resize({ width: target, height: target });
    } else if (Math.max(original.width, original.height) > 1600) {
      context.resize(original.width >= original.height ? { width: 1600, height: null } : { width: null, height: 1600 });
    }
    const main: ImageRef = await context.renderAsync();
    refs.push(main);
    stage = "JPEG 저장";
    const saved: { uri: string } = await main.saveAsync({ format: SaveFormat.JPEG, compress: 0.9 });
    stage = "변환 파일 확인";
    files.push({ file: new File(saved.uri), originalBytes: source.size });
    if (profile) {
      stage = "썸네일 사진 읽기";
      // Reopen the saved JPEG to avoid passing a native shared image between contexts.
      const thumbnailContext: ImageManipulatorContext = ImageManipulator.manipulate(saved.uri);
      contexts.push(thumbnailContext);
      const side: number = Math.min(128, main.width);
      stage = "썸네일 크기 조정";
      thumbnailContext.resize({ width: side, height: side });
      const thumbnail: ImageRef = await thumbnailContext.renderAsync();
      refs.push(thumbnail);
      stage = "썸네일 JPEG 저장";
      const savedThumbnail: { uri: string } = await thumbnail.saveAsync({ format: SaveFormat.JPEG, compress: 0.9 });
      stage = "썸네일 파일 확인";
      files.push({ file: new File(savedThumbnail.uri), originalBytes: source.size });
    }
    return files;
  } catch (error: unknown) {
    for (const photo of files) deleteTemporary(photo.file);
    if (error instanceof ApiError) throw error;
    throw new PhotoPreparationError(stage, error);
  } finally {
    for (const ref of refs) ref.release();
    for (const context of contexts) context.release();
  }
}

function deleteTemporary(file: File): void {
  try { if (file.exists) file.delete(); } catch { /* Cache cleanup must not hide the upload result. */ }
}

export async function uploadPhotos(accessToken: string, purpose: UploadPurpose, uris: readonly string[]): Promise<string> {
  const profile: boolean = purpose === "PROFILE";
  const limit: number = (profile ? 5 : 50) * 1024 * 1024;
  if (uris.length === 0 || uris.length > 5 || (profile && uris.length !== 1)) {
    throw new ApiError("사진은 1~5장, 프로필 사진은 1장을 선택해주세요.");
  }
  let totalOriginalBytes: number = 0;
  for (const uri of uris) {
    const size: number = new File(uri).size;
    if (size <= 0 || size > limit) throw new ApiError("사진을 확인해주세요. 용량이 너무 크면 더 작은 사진을 선택해주세요.");
    totalOriginalBytes += size;
  }
  if (totalOriginalBytes > limit) throw new ApiError("사진 용량이 너무 커요. 사진 수를 줄이거나 더 작은 사진을 선택해주세요.");
  const prepared: PreparedPhoto[] = [];
  try {
    // Process and release one native image at a time, including multi-photo identification.
    for (const uri of uris) prepared.push(...await preparePhoto(uri, profile));
    const totalBytes: number = prepared.reduce((sum: number, photo: PreparedPhoto): number => sum + photo.file.size, 0);
    if (totalBytes > limit) throw new ApiError("사진 용량이 너무 커요. 사진 수를 줄이거나 더 작은 사진을 선택해주세요.");
    const session: UploadSession = await apiRequest<UploadSession>("/api/image-upload-sessions", {
      method: "POST", accessToken,
      json: { purpose, files: prepared.map((photo: PreparedPhoto) => ({ bytes: photo.file.size, originalBytes: photo.originalBytes })) },
      label: "issue-image-upload", logResponseBody: false,
    });
    if (typeof session.uploadSessionId !== "string" || !Array.isArray(session.files) || session.files.length !== prepared.length) {
      throw new ApiError("사진을 올리지 못했어요. 다시 시도해주세요.", undefined, "invalid-response");
    }
    for (let index: number = 0; index < prepared.length; index++) {
      const target: UploadTarget = session.files[index];
      if (target.index !== index || !target.uploadUrl.startsWith("https://")) {
        throw new ApiError("사진을 올리지 못했어요. 다시 시도해주세요.", undefined, "invalid-response");
      }
      const headers: Record<string, string> = {};
      for (const [name, values] of Object.entries(target.headers)) headers[name] = values.join(",");
      const controller: AbortController = new AbortController();
      const timeout: ReturnType<typeof setTimeout> = setTimeout((): void => controller.abort(), 60_000);
      try {
        // Do not send backend bearer credentials to S3 or log presigned URLs/headers.
        const response: Awaited<ReturnType<typeof expoFetch>> = await expoFetch(target.uploadUrl, {
          method: "PUT", headers, body: prepared[index].file, signal: controller.signal,
        });
        if (!response.ok) throw new ApiError("사진 업로드에 실패했습니다. 다시 시도해주세요.", response.status);
      } catch (error: unknown) {
        if (error instanceof ApiError) throw error;
        throw new ApiError("사진 업로드에 연결하지 못했습니다. 다시 시도해주세요.", undefined, controller.signal.aborted ? "timeout" : "network");
      } finally { clearTimeout(timeout); }
    }
    return session.uploadSessionId;
  } finally {
    for (const photo of prepared) deleteTemporary(photo.file);
  }
}
