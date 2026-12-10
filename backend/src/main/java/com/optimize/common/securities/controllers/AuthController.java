package com.optimize.common.securities.controllers;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import com.optimize.common.securities.dto.DeviceInfoDto;
import com.optimize.common.securities.exception.InvalidLicenceException;
import com.optimize.common.securities.exception.LicenceExpiredException;
import com.optimize.common.securities.models.DeploymentLicence;
import com.optimize.common.securities.models.RefreshToken;
import com.optimize.common.securities.payload.request.LoginRequest;
import com.optimize.common.securities.payload.request.LogoutRequest;
import com.optimize.common.securities.payload.request.SignupRequest;
import com.optimize.common.securities.payload.request.TokenRefreshRequest;
import com.optimize.common.securities.payload.response.JwtResponse;
import com.optimize.common.securities.payload.response.MessageResponse;
import com.optimize.common.securities.payload.response.TokenRefreshResponse;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.facade.AuthClientDiscoveryResponse;
import com.optimize.common.securities.security.facade.AuthRateLimiter;
import com.optimize.common.securities.security.facade.LogoutResponse;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import com.optimize.common.securities.security.facade.SessionProfileResponse;
import com.optimize.common.securities.security.jwt.DeviceAuthorizationFilter;
import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.jwt.exception.TokenRefreshException;
import com.optimize.common.securities.security.services.RefreshTokenService;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import com.optimize.common.securities.service.DeploymentLicenceService;
import com.optimize.common.securities.service.LicenceService;
import com.optimize.common.securities.service.UserAuthorizedDeviceService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@SecurityRequirement(name = "bearerAuth")
@Slf4j
public class AuthController {
  private AuthenticationManager authenticationManager;
  private JwtUtils jwtUtils;
  private RefreshTokenService refreshTokenService;
  private UserDetailsServiceImpl userDetailsService;
  private DeploymentLicenceService deploymentLicenceService;
  private LicenceService licenceService;
  private UserAuthorizedDeviceService userAuthorizedDeviceService;
  private UserRepository userRepository;
  private SecurityAuthFacade securityAuthFacade;
  private SecurityAuthProperties securityAuthProperties;
  private AuthRateLimiter authRateLimiter;
  private Clock clock = Clock.systemDefaultZone();

  @Autowired(required = false)
  public void setClock(Clock clock) {
    if (clock != null) {
      this.clock = clock;
    }
  }

  @GetMapping("/config")
  public ResponseEntity<AuthClientDiscoveryResponse> getAuthConfig(
      @RequestParam(name = "channel", required = false, defaultValue = "web") String channel) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(securityAuthFacade.getPublicAuthConfig(channel));
  }

  @GetMapping("/me")
  public ResponseEntity<SessionProfileResponse> getCurrentSessionProfile(
      Authentication authentication,
      HttpServletRequest request) {
    DeviceInfoDto deviceInfo = userAuthorizedDeviceService.fromLoginRequest(
        request.getHeader(DeviceAuthorizationFilter.DEVICE_ID_HEADER),
        request.getHeader("X-Device-Label"),
        request.getHeader("X-Device-Platform"),
        request.getHeader("X-Device-Model"),
        request.getHeader("X-App-Version"));
    SessionProfileResponse profile = securityAuthFacade.buildSessionProfile(authentication, deviceInfo, true);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(profile);
  }

  @PostMapping("/logout")
  public ResponseEntity<LogoutResponse> logout(
      Authentication authentication,
      @RequestBody(required = false) LogoutRequest request) {
    LogoutResponse response = securityAuthFacade.logout(authentication, request);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(response);
  }

  @PostMapping("/signin")
  public ResponseEntity<?> authenticateUser(
      @Valid @RequestBody LoginRequest loginRequest,
      HttpServletRequest httpRequest) {
    securityAuthFacade.requireLegacyPasswordFlowEnabled();

    String clientIp = resolveClientIp(httpRequest);
    authRateLimiter.checkAllowed("signin", clientIp, loginRequest.getUsername());

    Authentication authentication;
    try {
      authentication = authenticationManager
          .authenticate(new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));
      authRateLimiter.recordSuccess("signin", clientIp, loginRequest.getUsername());
    } catch (AuthenticationException ex) {
      authRateLimiter.recordFailure("signin", clientIp, loginRequest.getUsername());
      throw ex;
    }

    DeploymentLicence deploymentLicence = deploymentLicenceService.getLicence();
    if (Objects.isNull(deploymentLicence) || !licenceService.isValidLicence(deploymentLicence.getActivationCode())) {
      log.error("Licence non trouvée pour le code : {}", deploymentLicence != null ? deploymentLicence.getActivationCode() : "null");
      throw new LicenceExpiredException("Aucune licence valide trouvée !");
    }

    if (LocalDate.now(clock).isBefore(deploymentLicence.getIssuedDate())) {
      throw new InvalidLicenceException("La date du système est invalide");
    }

    SecurityContextHolder.getContext().setAuthentication(authentication);
    String jwt = jwtUtils.generateJwtToken(authentication);

    UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

    DeviceInfoDto deviceInfo = userAuthorizedDeviceService.fromLoginRequest(
        loginRequest.getDeviceId(),
        loginRequest.getDeviceLabel(),
        loginRequest.getPlatform(),
        loginRequest.getModel(),
        loginRequest.getAppVersion());
    userAuthorizedDeviceService.validateAndRegisterOnLogin(userDetails.getId(), deviceInfo);

    List<String> roles = userDetails.getAuthorities().stream().map(GrantedAuthority::getAuthority)
        .collect(Collectors.toList());
    RefreshToken refreshToken = refreshTokenService.createRefreshToken(userDetails.getId());

    JwtResponse jwtResponse = new JwtResponse(jwt, refreshToken.getToken(), userDetails.getId(),
        userDetails.getUsername(), userDetails.getEmail(), roles, userDetails.getProfil());
    jwtResponse.setAgencyId(userDetails.getAgencyId());
    jwtResponse.setDeviceRestrictionActive(
        userAuthorizedDeviceService.isRestrictionActiveForUserId(userDetails.getId()));
    userRepository.findById(userDetails.getId()).ifPresent(user -> {
      if (user.getUserAccount() != null) {
        jwtResponse.setMustChangePassword(Boolean.TRUE.equals(user.getUserAccount().getMustChangePassword()));
      }
    });
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(jwtResponse);
  }

  @PostMapping("/signup")
  public ResponseEntity<?> registerUser(@Valid @RequestBody SignupRequest signUpRequest) {
    userDetailsService.registerUser(signUpRequest);
    return ResponseEntity.ok(new MessageResponse("User registered successfully!"));
  }

  @PostMapping("/refreshtoken")
  public ResponseEntity<?> refreshtoken(
      @Valid @RequestBody TokenRefreshRequest request,
      HttpServletRequest httpRequest) {
    securityAuthFacade.requireLegacyPasswordFlowEnabled();

    String clientIp = resolveClientIp(httpRequest);
    String requestRefreshToken = request.getRefreshToken();
    authRateLimiter.checkAllowed("refreshtoken", clientIp, "refresh");

    return refreshTokenService.findByToken(requestRefreshToken)
        .map(stored -> {
          RefreshToken activeToken = securityAuthProperties.isRotateLegacyRefreshToken()
              ? refreshTokenService.rotateRefreshToken(stored)
              : refreshTokenService.verifyExpiration(stored);
          return Optional.ofNullable(activeToken.getUser())
              .map(user -> {
                authRateLimiter.recordSuccess("refreshtoken", clientIp, "refresh");
                DeviceInfoDto deviceInfo = userAuthorizedDeviceService.fromLoginRequest(
                    request.getDeviceId(),
                    request.getDeviceLabel(),
                    request.getPlatform(),
                    request.getModel(),
                    request.getAppVersion());
                userAuthorizedDeviceService.validateAndRegisterOnLogin(user.getId(), deviceInfo);
                String token = jwtUtils.generateTokenFromUsername(user.getUsername());
                TokenRefreshResponse response = new TokenRefreshResponse(token, activeToken.getToken());
                response.setDeviceRestrictionActive(
                    userAuthorizedDeviceService.isRestrictionActiveForUserId(user.getId()));
                return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(response);
              })
              .orElseThrow(() -> new TokenRefreshException(requestRefreshToken,
                  "Refresh token user not found!"));
        })
        .orElseThrow(() -> {
          authRateLimiter.recordFailure("refreshtoken", clientIp, "refresh");
          return new TokenRefreshException(requestRefreshToken, "Refresh token is not in database!");
        });
  }

  private static String resolveClientIp(HttpServletRequest request) {
    if (request == null) {
      return "unknown";
    }
    String forwarded = request.getHeader("X-Forwarded-For");
    if (StringUtils.hasText(forwarded)) {
      return forwarded.split(",")[0].trim();
    }
    return request.getRemoteAddr();
  }

  @Autowired
  public void setAuthenticationManager(AuthenticationManager authenticationManager) {
    this.authenticationManager = authenticationManager;
  }

  @Autowired
  public void setJwtUtils(JwtUtils jwtUtils) {
    this.jwtUtils = jwtUtils;
  }

  @Autowired
  public void setRefreshTokenService(RefreshTokenService refreshTokenService) {
    this.refreshTokenService = refreshTokenService;
  }

  @Autowired
  public void setUserDetailsService(UserDetailsServiceImpl userDetailsService) {
    this.userDetailsService = userDetailsService;
  }

  @Autowired
  public void setDeploymentLicenceService(DeploymentLicenceService deploymentLicenceService) {
    this.deploymentLicenceService = deploymentLicenceService;
  }

  @Autowired
  public void setLicenceService(LicenceService licenceService) {
    this.licenceService = licenceService;
  }

  @Autowired
  public void setUserAuthorizedDeviceService(UserAuthorizedDeviceService userAuthorizedDeviceService) {
    this.userAuthorizedDeviceService = userAuthorizedDeviceService;
  }

  @Autowired
  public void setUserRepository(UserRepository userRepository) {
    this.userRepository = userRepository;
  }

  @Autowired
  public void setSecurityAuthFacade(SecurityAuthFacade securityAuthFacade) {
    this.securityAuthFacade = securityAuthFacade;
  }

  @Autowired
  public void setSecurityAuthProperties(SecurityAuthProperties securityAuthProperties) {
    this.securityAuthProperties = securityAuthProperties;
  }

  @Autowired
  public void setAuthRateLimiter(AuthRateLimiter authRateLimiter) {
    this.authRateLimiter = authRateLimiter;
  }
}
