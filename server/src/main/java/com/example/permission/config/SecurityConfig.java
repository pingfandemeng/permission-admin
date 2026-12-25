package com.example.permission.config;

import com.example.permission.security.JwtAuthenticationFilter;
import com.example.permission.security.RestAccessDeniedHandler;
import com.example.permission.security.RestAuthenticationEntryPoint;
import com.example.permission.security.crypto.CryptoBodyCodec;
import com.example.permission.security.crypto.CryptoErrorWriter;
import com.example.permission.security.crypto.CryptoFilter;
import com.example.permission.security.crypto.CryptoProperties;
import com.example.permission.security.crypto.CryptoRequestVerifier;
import com.example.permission.security.crypto.CryptoResponseEncryptor;
import com.example.permission.security.crypto.Sm2CryptoService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security 配置：
 * - 无状态（不建 Session），认证靠 JWT + Redis 会话
 * - 开启方法级鉴权 @PreAuthorize
 * - 401/403 返回 JSON
 */
@Configuration
@EnableWebSecurity
@EnableGlobalMethodSecurity(prePostEnabled = true)
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;

    /** 白名单：登录、验证码、国密握手、接口文档、错误页 */
    private static final String[] WHITE_LIST = {
            "/auth/login",
            "/auth/captcha",
            "/crypto/**",
            "/doc.html",
            "/webjars/**",
            "/swagger-resources/**",
            "/v3/api-docs/**",
            "/v2/api-docs/**",
            "/swagger-ui/**",
            "/favicon.ico",
            "/error"
    };

    @Bean
    public PasswordEncoder passwordEncoder() {
        // BCrypt 自带随机盐，cost=10 在安全与性能间平衡
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   CryptoProperties cryptoProperties,
                                                   Sm2CryptoService sm2CryptoService,
                                                   CryptoRequestVerifier cryptoRequestVerifier,
                                                   CryptoBodyCodec cryptoBodyCodec,
                                                   CryptoResponseEncryptor cryptoResponseEncryptor,
                                                   CryptoErrorWriter cryptoErrorWriter) throws Exception {
        // 手动 new，不加 @Component/@Bean，避免被 Spring Boot 自动注册为 Servlet Filter 导致重复执行
        CryptoFilter cryptoFilter = new CryptoFilter(cryptoProperties, sm2CryptoService,
                cryptoRequestVerifier, cryptoBodyCodec, cryptoResponseEncryptor, cryptoErrorWriter);
        http
                .csrf().disable()
                .httpBasic().disable()
                .formLogin().disable()
                .logout().disable()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .and()
                .exceptionHandling()
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler)
                .and()
                .authorizeRequests()
                .antMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .antMatchers(WHITE_LIST).permitAll()
                .anyRequest().authenticated()
                .and()
                // 顺序：先注册 jwt 的排序，再把 crypto 插在 jwt 之前（先解密 body/Token，再 JWT 认证）
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(cryptoFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    /**
     * 关闭 JwtAuthenticationFilter 的 Servlet 容器自动注册：
     * 它带 @Component 且继承 OncePerRequestFilter，Boot 会自动再注册一次；
     * 重复执行那次位于 Security 链之外，读不到 CryptoFilter 解密出的 Token，也浪费性能。
     */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration(
            JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
