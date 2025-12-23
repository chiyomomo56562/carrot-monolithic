package com.carrot.app.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;

import com.carrot.app.global.security.CustomLoginFilter;
import com.carrot.app.global.security.JwtAuthenticationFilter;
import com.carrot.app.global.security.JwtUtil;
import com.carrot.app.global.security.LoginSuccessHandler;
import com.carrot.app.global.security.CustomLogoutHandler;
import com.carrot.app.domain.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

	private final JwtUtil jwtUtil;
	private final AuthenticationConfiguration authenticationConfiguration;
	private final LoginSuccessHandler loginSuccessHandler;
	private final CustomLogoutHandler customLogoutHandler;
	private final UserRepository userRepository;

	@Bean
	public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {

		// CustomLoginFilter 설정
		CustomLoginFilter customLoginFilter = new CustomLoginFilter(
				authenticationManager(authenticationConfiguration),
				userRepository);
		// successHandler 설정
		customLoginFilter.setAuthenticationSuccessHandler(loginSuccessHandler);
		// 로그인 처리 URL 설정
		customLoginFilter.setFilterProcessesUrl("/api/auth/login");

		http
				.csrf(csrf -> csrf
						.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
						.csrfTokenRequestHandler(new XorCsrfTokenRequestAttributeHandler()) // BREACH 공격 방지를 위한
																							// XorCsrfToken 처리
						.ignoringRequestMatchers("/h2-console/**"))
				.formLogin(form -> form.disable())
				.httpBasic(httpBasic -> httpBasic.disable())
				// H2 Console
				.headers(headers -> headers.frameOptions(frameOptions -> frameOptions.disable()))
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

				.authorizeHttpRequests(auth -> auth
						// Static resources
						.requestMatchers("/css/**", "/js/**", "/images/**", "/favicon.ico")
						.permitAll()
						.requestMatchers("/h2-console/**").permitAll()
						// Public pages (Login, Signup, Landing)
						.requestMatchers("/", "/api/users/login", "/api/users/signup", "/api/users/email-exists",
								"/api/users/nickname-exists", "/api/users/email-verify")
						.permitAll()
						// 카테고리 열람, 상품 페이지 열람
						.requestMatchers("/api/categories")
						.permitAll()
						// 상품 페이지 설정
						.requestMatchers(HttpMethod.PATCH, "/api/products/{productId}").authenticated()
						.requestMatchers(HttpMethod.POST, "/api/products").authenticated()
						.requestMatchers(HttpMethod.GET, "/api/products/", "/api/products/{productId}")
						.permitAll()
						// 검색 설정
						.requestMatchers(HttpMethod.GET, "/api/products/search/**").permitAll()
						// WebSocket Handshake
						.requestMatchers("/ws-chat/**").permitAll()
						// Swagger UI & API Docs
						.requestMatchers("/v3/api-docs/**", "/swagger-ui/**",
								"/swagger-resources/**")
						.permitAll()
						.anyRequest().authenticated())

				// 로그아웃 시 관련 쿠키 삭제
				.logout(logout -> logout
						.logoutUrl("/api/auth/logout")
						.addLogoutHandler(customLogoutHandler)
						.deleteCookies("accessToken", "refreshToken")
						.logoutSuccessUrl("/"))

				// JWT 검증 필터 추가
				.addFilterBefore(new JwtAuthenticationFilter(jwtUtil),
						UsernamePasswordAuthenticationFilter.class)
				// 로그인 필터 추가
				.addFilterAt(customLoginFilter, UsernamePasswordAuthenticationFilter.class);

		return http.build();
	}

	// 비밀번호 암호화를 위한 빈
	@Bean
	public BCryptPasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration)
			throws Exception {
		return authenticationConfiguration.getAuthenticationManager();
	}

	@Bean
	public CsrfTokenRepository csrfTokenRepository() {
		return CookieCsrfTokenRepository.withHttpOnlyFalse();
	}
}
