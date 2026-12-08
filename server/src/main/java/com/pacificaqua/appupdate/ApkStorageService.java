package com.pacificaqua.appupdate;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.config.AppProperties;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ApkStorageService {
  private static final Pattern SAFE_NAME = Pattern.compile("^[a-zA-Z0-9._-]{1,180}\\.apk$");
  private static final long MAX_BYTES = 80L * 1024 * 1024;

  private final AppProperties props;
  private Path apksRoot;

  public ApkStorageService(AppProperties props) {
    this.props = props;
  }

  @PostConstruct
  void init() throws IOException {
    apksRoot = Path.of(props.getUpload().getDir()).toAbsolutePath().normalize().resolve("apks");
    Files.createDirectories(apksRoot);
  }

  public Path root() {
    return apksRoot;
  }

  /** Saves APK as pacific-aqua-field-{versionCode}.apk and returns public path. */
  public String store(int versionCode, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw ApiException.badRequest("APK file is required");
    }
    String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
    if (!original.endsWith(".apk")) {
      throw ApiException.badRequest("File must be an .apk");
    }
    if (file.getSize() > MAX_BYTES) {
      throw ApiException.badRequest("APK exceeds 80MB limit");
    }
    String contentType = file.getContentType();
    if (contentType != null
        && !contentType.isBlank()
        && !contentType.contains("android")
        && !contentType.contains("octet-stream")
        && !contentType.contains("zip")) {
      throw ApiException.badRequest("Invalid APK content type");
    }

    String filename = "pacific-aqua-field-" + versionCode + ".apk";
    Path target = apksRoot.resolve(filename).normalize();
    if (!target.startsWith(apksRoot)) {
      throw ApiException.badRequest("Invalid APK path");
    }
    try (InputStream in = file.getInputStream()) {
      Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      throw new ApiException(
          org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
          "UPLOAD_FAILED",
          "Could not store APK");
    }
    return "/uploads/apks/" + filename;
  }

  public Resource open(String filename) {
    if (filename == null || !SAFE_NAME.matcher(filename).matches()) {
      throw ApiException.badRequest("Invalid APK name");
    }
    Path file = apksRoot.resolve(filename).normalize();
    if (!file.startsWith(apksRoot) || !Files.isRegularFile(file)) {
      throw ApiException.notFound("APK not found");
    }
    return new FileSystemResource(file);
  }
}
