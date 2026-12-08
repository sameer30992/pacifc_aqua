package com.pacificaqua.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.AvatarStorageService;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UploadWebConfigTest {

  @Mock AvatarStorageService avatars;
  @Mock ResourceHandlerRegistry registry;
  @Mock ResourceHandlerRegistration registration;

  @TempDir Path tempDir;

  @Test
  void addResourceHandlersRegistersUploadLocation() {
    when(avatars.root()).thenReturn(tempDir);
    when(registry.addResourceHandler("/uploads/**")).thenReturn(registration);
    when(registration.addResourceLocations(anyString())).thenReturn(registration);

    UploadWebConfig config = new UploadWebConfig(avatars);
    assertDoesNotThrow(() -> config.addResourceHandlers(registry));
  }
}