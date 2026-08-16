package com.qcby.agent.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.server.ErrorPage;
import org.springframework.boot.web.server.ErrorPageRegistrar;
import org.springframework.boot.web.server.ErrorPageRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Autowired
    private ApiKeyAuthInterceptor apiKeyAuthInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(apiKeyAuthInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/**",
                        "/api/auth/current-user",
                        "/api/system/env",
                        "/actuator/**",
                        "/error"
                );
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/rag/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
        registry.addViewController("/chat").setViewName("forward:/index.html");
        registry.addViewController("/agent").setViewName("forward:/index.html");
        registry.addViewController("/knowledge").setViewName("forward:/index.html");
        registry.addViewController("/index").setViewName("forward:/index.html");
        registry.addViewController("/home").setViewName("forward:/index.html");
        registry.addViewController("/login").setViewName("forward:/index.html");
        registry.addViewController("/register").setViewName("forward:/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**", "/js/**", "/css/**", "/img/**")
                .addResourceLocations("classpath:/static/assets/", "classpath:/static/js/",
                                     "classpath:/static/css/", "classpath:/static/img/");
    }

    /**
     * SPA 路由兜底：当 Spring 找不到任何显式映射（/asdf123 等客户端路由）时，
     * 把 404 错误页转发到 index.html，让 Vue Router 决定最终去向（经过 catchAll→/home）。
     * 排除 /api/** /actuator/** /error 这些真实后端路径，避免错误被吞。
     */
    @Controller
    public static class SpaFallbackController {
        @RequestMapping(value = {
                "/spa-404-fallback"
        })
        public String spaFallback(HttpServletRequest request) {
            String uri = request.getRequestURI();
            // 后端真实 API / 管理路径 → 不吞错误，交给 Spring
            if (uri.startsWith("/api/") || uri.startsWith("/actuator/") || "/error".equals(uri)) {
                return "forward:/error";
            }
            // 所有客户端路径 → 交回 SPA
            return "forward:/index.html";
        }
    }

    /**
     * 把所有 404 错误重定向到上面的兜底入口（等价于 WebMvc 的 addViewControllers /** 但不覆盖 /api）
     */
    @Bean
    public ErrorPageRegistrar spaErrorPageRegistrar() {
        return (ErrorPageRegistry registry) ->
                registry.addErrorPages(new ErrorPage(HttpStatus.NOT_FOUND, "/spa-404-fallback"));
    }
}
