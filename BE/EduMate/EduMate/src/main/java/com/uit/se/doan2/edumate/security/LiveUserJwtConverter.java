package com.uit.se.doan2.edumate.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.user.domain.entity.User;
import com.uit.se.doan2.edumate.user.repository.UserRepository;

@Component
public class LiveUserJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {
    private final UserRepository userRepository;

    public LiveUserJwtConverter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Long id = Long.valueOf(jwt.getSubject());
        long version = ((Number) jwt.getClaims().get("ver")).longValue();
        User user = userRepository.findWithRolesById(id)
                .orElseThrow(() -> new InvalidBearerTokenException("Invalid token"));
        if (!user.isEnabled() || user.getTokenVersion() != version) {
            throw new InvalidBearerTokenException("Invalid token");
        }
        List<SimpleGrantedAuthority> authorities = user.getRoles().stream()
                .map(role -> new SimpleGrantedAuthority(role.getCode().authority()))
                .toList();
        CurrentUser principal = new CurrentUser(id, user.getUsername(), version);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
    }
}
