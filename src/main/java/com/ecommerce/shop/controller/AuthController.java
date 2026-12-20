package com.ecommerce.shop.controller;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.dto.LoginRequest;
import com.ecommerce.shop.dto.LoginResponse;
import com.ecommerce.shop.dto.RegisterRequest;
import com.ecommerce.shop.dto.UserVO;
import com.ecommerce.shop.entity.AppUser;
import com.ecommerce.shop.repository.AppUserRepository;
import com.ecommerce.shop.security.JwtTokenProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

/** 注册 / 登录 / 当前用户 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;

    public AuthController(AppUserRepository userRepository, PasswordEncoder passwordEncoder,
                          AuthenticationManager authenticationManager, JwtTokenProvider tokenProvider) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
    }

    @PostMapping("/register")
    public ResponseEntity<Result<UserVO>> register(@Valid @RequestBody RegisterRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw BizException.conflict("用户名已存在");
        }
        String nickname = request.getNickname() == null || request.getNickname().isBlank()
                ? request.getUsername() : request.getNickname();
        AppUser user = new AppUser(null, request.getUsername(),
                passwordEncoder.encode(request.getPassword()), nickname, "USER", null, null);
        userRepository.save(user);
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.ok(UserVO.from(user)));
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
        org.springframework.security.core.userdetails.User principal =
                (org.springframework.security.core.userdetails.User) authentication.getPrincipal();
        String role = principal.getAuthorities().iterator().next().getAuthority()
                .replaceFirst("^ROLE_", "");
        AppUser user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> BizException.notFound("用户不存在"));
        String token = tokenProvider.createToken(principal.getUsername(), role);
        return Result.ok(new LoginResponse(token, user.getUsername(), user.getNickname(), role,
                tokenProvider.getExpiresInSeconds()));
    }

    @GetMapping("/me")
    public Result<UserVO> me(@AuthenticationPrincipal String username) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> BizException.notFound("用户不存在"));
        return Result.ok(UserVO.from(user));
    }
}
