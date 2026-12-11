package com.platform.auth;

import com.platform.domain.PlatformUserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformUserDetailsService implements UserDetailsService {

	private final PlatformUserRepository userRepository;

	public PlatformUserDetailsService(PlatformUserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String username) {
		return userRepository.findByUsername(username)
				.map(user -> new PlatformPrincipal(user, java.util.Set.of(user.getRole())))
				.orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
	}

}
