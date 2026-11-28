package com.pacificaqua.config;

import com.pacificaqua.common.AvatarStorageService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class UploadWebConfig implements WebMvcConfigurer {
  private final AvatarStorageService avatars;

  public UploadWebConfig(AvatarStorageService avatars) {
    this.avatars = avatars;
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    String location = avatars.root().toUri().toString();
    if (!location.endsWith("/")) location = location + "/";
    registry.addResourceHandler("/uploads/**")
        .addResourceLocations(location);
  }
}
