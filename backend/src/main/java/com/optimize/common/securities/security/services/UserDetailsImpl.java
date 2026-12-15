package com.optimize.common.securities.security.services;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import com.optimize.common.securities.models.User;
import lombok.Getter;
import lombok.Setter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.fasterxml.jackson.annotation.JsonIgnore;

public class UserDetailsImpl implements UserDetails {
  private static final long serialVersionUID = 1L;

  private Long id;

  private String username;

  private String email;

  @JsonIgnore
  private String password;
  @Getter
  @Setter
  private String profil;

  /** Current agency for Profil_Terrain; null for Profil_Global. */
  @Getter
  @Setter
  private Long agencyId;

  private Collection<? extends GrantedAuthority> authorities;

  private boolean enabled = true;

  public UserDetailsImpl(Long id, String username, String email, String password,
      Collection<? extends GrantedAuthority> authorities, String profil) {
    this(id, username, email, password, authorities, profil, null, true);
  }

  public UserDetailsImpl(Long id, String username, String email, String password,
      Collection<? extends GrantedAuthority> authorities, String profil, Long agencyId) {
    this(id, username, email, password, authorities, profil, agencyId, true);
  }

  public UserDetailsImpl(Long id, String username, String email, String password,
      Collection<? extends GrantedAuthority> authorities, String profil, Long agencyId, boolean enabled) {
    this.id = id;
    this.username = username;
    this.email = email;
    this.password = password;
    this.authorities = authorities;
    this.profil = profil;
    this.agencyId = agencyId;
    this.enabled = enabled;
  }

  public static UserDetailsImpl build(User user) {
    List<GrantedAuthority> authorities = user.getPermissions().stream()
                               .map(permission -> new SimpleGrantedAuthority(permission.getName()))
                               .collect(Collectors.toList());

    Long agencyId = null;
    boolean active = true;
    if (user.getUserAccount() != null) {
      agencyId = user.getUserAccount().getCurrentAgencyId();
      if (Boolean.FALSE.equals(user.getUserAccount().getActive())) {
        active = false;
      }
    }
    if (user.getState() != null && user.getState() != com.optimize.common.entities.enums.State.ENABLED) {
      active = false;
    }

    return new UserDetailsImpl(user.getId(),
                               user.getUsername(),
                               user.getEmail(),
                               user.getPassword(),
                               authorities,
                               user.getProfilName(),
                               agencyId,
                               active);
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return authorities;
  }

  public Long getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  @Override
  public String getPassword() {
    return password;
  }

  @Override
  public String getUsername() {
    return username;
  }

  @Override
  public boolean isAccountNonExpired() {
    return true;
  }

  @Override
  public boolean isAccountNonLocked() {
    return true;
  }

  @Override
  public boolean isCredentialsNonExpired() {
    return true;
  }

  @Override
  public boolean isEnabled() {
    return enabled;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o)
      return true;
    if (o == null || getClass() != o.getClass())
      return false;
    UserDetailsImpl user = (UserDetailsImpl) o;
    return Objects.equals(id, user.id);
  }
}
