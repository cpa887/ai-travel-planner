package com.example.backend.service;

import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.Set;
import java.util.UUID;

/**
 * MinIO 头像文件存储服务。
 */
@Service
@RequiredArgsConstructor
public class AvatarStorageService {

  private static final long MAX_FILE_SIZE = 2 * 1024 * 1024;

  private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
    "image/jpeg",
    "image/png",
    "image/webp"
  );

  private final MinioClient minioClient;

  @Value("${minio.bucket}")
  private String bucket;
  @Value("${minio.endpoint}")
  private String endpoint;

  /**
   * 上传用户头像并返回访问地址。
   */
  public String upload(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new IllegalArgumentException("头像文件不能为空");
    }

    if (file.getSize() > MAX_FILE_SIZE) {
      throw new IllegalArgumentException("头像文件不能超过 2MB");
    }

    String contentType = file.getContentType();
    if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
      throw new IllegalArgumentException("只允许上传 JPG、PNG 或 WEBP 图片");
    }

    String extension = switch (contentType) {
      case "image/jpeg" -> ".jpg";
      case "image/png" -> ".png";
      case "image/webp" -> ".webp";
      default -> throw new IllegalArgumentException("不支持的图片格式");
    };

    // 使用 UUID 生成对象名，不使用用户原始文件名。
    String objectName = "avatars/" + UUID.randomUUID() + extension;

    // 使用 try-with-resources，上传结束或发生异常时自动关闭文件流。
    try (InputStream inputStream = file.getInputStream()) {
      minioClient.putObject(
        PutObjectArgs.builder()
          .bucket(bucket)
          .object(objectName)
          .stream(inputStream, file.getSize(), -1)
          .contentType(contentType)
          .build()
      );
    } catch (Exception exception) {
      throw new IllegalStateException("头像上传失败", exception);
    }

    return endpoint + "/" + bucket + "/" + objectName;
  }

  /**
   * 删除当前 Bucket 中的头像。
   * 只允许删除 avatars/ 下的对象，避免误删其他文件。
   */
  public void deleteAvatar(String avatarUrl) {
    if (avatarUrl == null || avatarUrl.isBlank()) {
      return; // 用户没有头像，无需删除。
    }

    // 与 upload 方法生成的头像地址保持一致。
    String prefix = endpoint + "/" + bucket + "/";

    if (!avatarUrl.startsWith(prefix)) {
      throw new IllegalArgumentException("头像地址不属于当前 MinIO Bucket");
    }

    // MinIO 删除对象需要对象名，而不是完整 URL。
    // 例如：http://localhost:9000/travel-assets/avatars/abc.jpg
    // 提取为：avatars/abc.jpg
    String objectName = avatarUrl.substring(prefix.length());

    if (
      !objectName.startsWith("avatars/")
        || objectName.length() <= "avatars/".length()
        || objectName.contains("..")
        || objectName.contains("?")
        || objectName.contains("#")
    ) {
      throw new IllegalArgumentException("头像对象路径不合法");
    }

    try {
      minioClient.removeObject(
        RemoveObjectArgs.builder()
          .bucket(bucket)
          .object(objectName)
          .build()
      );
    } catch (Exception exception) {
      throw new IllegalStateException("MinIO 头像删除失败", exception);
    }
  }
}
