package com.pacificaqua.device;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.pacificaqua.config.AppProperties;
import jakarta.annotation.PostConstruct;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class FcmConfig {
  private static final Logger log = LoggerFactory.getLogger(FcmConfig.class);

  private final AppProperties props;
  private boolean ready;

  public FcmConfig(AppProperties props) {
    this.props = props;
  }

  @PostConstruct
  void init() {
    AppProperties.Fcm fcm = props.getFcm();
    if (!fcm.isEnabled()) {
      log.info("FCM disabled (app.fcm.enabled=false)");
      return;
    }
    try {
      GoogleCredentials credentials = loadCredentials(fcm);
      if (credentials == null) {
        log.warn("FCM enabled but no credentials — set APP_FCM_CREDENTIALS or APP_FCM_CREDENTIALS_JSON");
        return;
      }
      if (FirebaseApp.getApps().isEmpty()) {
        FirebaseOptions options = FirebaseOptions.builder().setCredentials(credentials).build();
        FirebaseApp.initializeApp(options);
      }
      ready = true;
      log.info("FCM initialized");
    } catch (Exception e) {
      log.error("FCM init failed: {}", e.getMessage());
    }
  }

  public boolean isReady() {
    return ready;
  }

  private GoogleCredentials loadCredentials(AppProperties.Fcm fcm) throws IOException {
    String json = fcm.getCredentialsJson();
    if (json != null && !json.isBlank()) {
      try (InputStream in = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))) {
        return GoogleCredentials.fromStream(in);
      }
    }
    String path = fcm.getCredentialsPath();
    if (path != null && !path.isBlank()) {
      Path p = Path.of(path);
      if (!Files.isRegularFile(p)) {
        log.warn("FCM credentials file missing: {}", path);
        return null;
      }
      try (InputStream in = Files.newInputStream(p)) {
        return GoogleCredentials.fromStream(in);
      }
    }
    return null;
  }
}
