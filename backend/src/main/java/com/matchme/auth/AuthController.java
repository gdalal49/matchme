package com.matchme.auth;

import com.matchme.auth.AuthDtos.AuthResponse;
import com.matchme.auth.AuthDtos.LoginRequest;
import com.matchme.auth.AuthDtos.RegisterRequest;
import com.matchme.auth.AuthDtos.UserProfileResponse;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public UserProfileResponse me(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return authService.getProfile(currentUser.id());
    }

    @PostMapping("/me/selfie")
    public UserProfileResponse uploadSelfie(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam("file") MultipartFile file
    ) {
        return authService.uploadSelfie(currentUser.id(), file);
    }

    @GetMapping("/me/selfie")
    public ResponseEntity<Resource> getSelfie(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        AuthService.LoadedSelfie selfie = authService.loadSelfie(currentUser.id());
        return ResponseEntity.ok()
                .contentType(selfie.mediaType())
                .body(selfie.resource());
    }
}
