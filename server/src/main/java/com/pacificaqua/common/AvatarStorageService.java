package com.pacificaqua.common;

import com.pacificaqua.config.AppProperties;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Persists browser data-URL photos to disk and returns a short public path
 * suitable for VARCHAR(255) avatar_path columns.
 */
@Service
public class AvatarStorageService {
  private static final Logger log = LoggerFactory.getLogger(AvatarStorageService.class);
  private static final Set<String> ALLOWED = Set.of("jpg", "jpeg", "png", "webp", "gif");
  private static final Pattern SAFE_EXISTING = Pattern.compile(
      "^/(uploads/(avatars|products)/[a-f0-9]{16,64}\\.(jpg|jpeg|png|webp|gif)|assets/[a-zA-Z0-9._/-]{1,200})$");
  private static final Pattern UPLOAD_FILE = Pattern.compile(
      "^/uploads/(avatars|products)/[a-f0-9]{16,64}\\.(jpg|jpeg|png|webp|gif)$");

  private final AppProperties props;
  private Path root;

  public AvatarStorageService(AppProperties props) {
    this.props = props;
  }

  @PostConstruct
  void init() throws IOException {
    root = Path.of(props.getUpload().getDir()).toAbsolutePath().normalize();
    Files.createDirectories(root.resolve("avatars"));
    Files.createDirectories(root.resolve("products"));
  }

  public Path root() {
    return root;
  }

  /**
   * @param input data URL, existing /uploads path, or null/blank to clear
   * @return stored public path like /uploads/avatars/….jpg, or null
   */
  public String persist(String input) {
    return persistReplacing(input, "avatars", null);
  }

  public String persist(String input, String previousPath) {
    return persistReplacing(input, "avatars", previousPath);
  }

  /** Same as {@link #persist(String)} but under {@code /uploads/products/}. */
  public String persistProduct(String input) {
    return persistReplacing(input, "products", null);
  }

  public String persistProduct(String input, String previousPath) {
    return persistReplacing(input, "products", previousPath);
  }

  private String persistReplacing(String input, String folder, String previousPath) {
    if (input == null || input.isBlank()) {
      deleteIfManaged(previousPath);
      return null;
    }
    String trimmed = input.trim();
    if (!trimmed.startsWith("data:")) {
      // Seeded products use "assets/…" without a leading slash; normalize.
      String path = trimmed.startsWith("/") ? trimmed : "/" + trimmed;
      if (path.contains("..") || path.contains("\\") || !SAFE_EXISTING.matcher(path).matches()) {
        throw ApiException.badRequest("Invalid image path");
      }
      if (previousPath != null && !previousPath.equals(path)) {
        deleteIfManaged(previousPath);
      }
      return path;
    }
    if (!folder.equals("avatars") && !folder.equals("products")) {
      throw ApiException.badRequest("Invalid upload folder");
    }
    int comma = trimmed.indexOf(',');
    if (comma < 0) throw ApiException.badRequest("Invalid image data");
    String meta = trimmed.substring(5, comma).toLowerCase(Locale.ROOT);
    if (!meta.contains("base64")) throw ApiException.badRequest("Image must be base64");
    String ext = extensionFromMeta(meta);
    if (!ALLOWED.contains(ext)) throw ApiException.badRequest("Image type not allowed");

    byte[] bytes;
    try {
      bytes = Base64.getDecoder().decode(trimmed.substring(comma + 1));
    } catch (IllegalArgumentException e) {
      throw ApiException.badRequest("Invalid image encoding");
    }
    if (bytes.length == 0) throw ApiException.badRequest("Empty image");
    if (bytes.length > MediaLimits.MAX_BYTES) {
      throw ApiException.badRequest(MediaLimits.SIZE_MESSAGE);
    }
    String detected = detectImageExt(bytes);
    if (detected == null) throw ApiException.badRequest("File is not a valid image");
    // Prefer sniffed type over client-declared MIME
    ext = detected;

    String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;
    Path dest = root.resolve(folder).resolve(filename).normalize();
    if (!dest.startsWith(root.resolve(folder))) {
      throw ApiException.badRequest("Invalid image path");
    }
    try {
      Files.write(dest, bytes);
    } catch (IOException e) {
      throw ApiException.badRequest("Could not save image");
    }
    String publicPath = "/uploads/" + folder + "/" + filename;
    if (previousPath != null && !previousPath.equals(publicPath)) {
      deleteIfManaged(previousPath);
    }
    return publicPath;
  }

  /** Delete a managed upload file if the path looks like one we wrote. */
  public void deleteIfManaged(String publicPath) {
    if (publicPath == null || publicPath.isBlank()) return;
    String path = publicPath.trim();
    if (!UPLOAD_FILE.matcher(path).matches()) return;
    String relative = path.substring("/uploads/".length());
    Path dest = root.resolve(relative).normalize();
    if (!dest.startsWith(root)) return;
    try {
      boolean deleted = Files.deleteIfExists(dest);
      if (deleted) log.info("Deleted unused upload {}", path);
    } catch (IOException e) {
      log.warn("Could not delete upload {}: {}", path, e.toString());
    }
  }

  public boolean isManagedUpload(String publicPath) {
    return publicPath != null && UPLOAD_FILE.matcher(publicPath.trim()).matches();
  }

  /** List managed files under avatars/ and products/. */
  public Stream<Path> listManagedFiles() throws IOException {
    Path avatars = root.resolve("avatars");
    Path products = root.resolve("products");
    Stream<Path> a = Files.exists(avatars) ? Files.list(avatars) : Stream.empty();
    Stream<Path> p = Files.exists(products) ? Files.list(products) : Stream.empty();
    return Stream.concat(a, p).filter(Files::isRegularFile);
  }

  public String toPublicPath(Path file) {
    Path rel = root.relativize(file.normalize());
    return "/uploads/" + rel.toString().replace('\\', '/');
  }

  private static String extensionFromMeta(String meta) {
    String mime = meta.split(";")[0].trim();
    if (!mime.startsWith("image/")) return "";
    return mime.substring("image/".length()).trim();
  }

  private static String detectImageExt(byte[] b) {
    if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
      return "jpg";
    }
    if (b.length >= 8
        && (b[0] & 0xFF) == 0x89
        && b[1] == 0x50
        && b[2] == 0x4E
        && b[3] == 0x47) {
      return "png";
    }
    if (b.length >= 6
        && b[0] == 'G'
        && b[1] == 'I'
        && b[2] == 'F'
        && b[3] == '8'
        && (b[4] == '7' || b[4] == '9')
        && b[5] == 'a') {
      return "gif";
    }
    if (b.length >= 12
        && b[0] == 'R'
        && b[1] == 'I'
        && b[2] == 'F'
        && b[3] == 'F'
        && b[8] == 'W'
        && b[9] == 'E'
        && b[10] == 'B'
        && b[11] == 'P') {
      return "webp";
    }
    return null;
  }
}
