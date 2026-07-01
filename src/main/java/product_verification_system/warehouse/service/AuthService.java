package product_verification_system.warehouse.service;

import product_verification_system.warehouse.dto.AuthRequest;
import product_verification_system.warehouse.dto.AuthResponse;
import product_verification_system.warehouse.entity.AppUser;
import product_verification_system.warehouse.repository.AppUserRepository;
import product_verification_system.warehouse.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final AppUserRepository appUserRepository;
    private final JwtService jwtService;

    public AuthResponse login(AuthRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));

        UserDetails userDetails = userDetailsService.loadUserByUsername(request.username());
        AppUser appUser = appUserRepository.findByUsername(request.username()).orElseThrow();

        String token = jwtService.generateToken(userDetails, appUser.getRole().name());
        return new AuthResponse(token, appUser.getUsername(), appUser.getRole().name());
    }
}
