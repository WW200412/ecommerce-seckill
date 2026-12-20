package com.ecommerce.shop.controller;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.dto.ProfileUpdateRequest;
import com.ecommerce.shop.dto.UserVO;
import com.ecommerce.shop.entity.AppUser;
import com.ecommerce.shop.repository.AppUserRepository;
import com.ecommerce.shop.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 个人中心：头像上传、昵称与收货地址修改 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    private static final Set<String> ALLOWED_EXT = Set.of("jpg", "jpeg", "png", "webp", "gif");
    private static final long MAX_SIZE = 2 * 1024 * 1024;

    private final AppUserRepository userRepository;
    private final CurrentUser currentUser;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.upload.dir:upload-data}")
    private String uploadDir;

    public UserController(AppUserRepository userRepository, CurrentUser currentUser,
                          PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.currentUser = currentUser;
        this.passwordEncoder = passwordEncoder;
    }

    /** 修改登录密码：校验原密码后加密保存新密码 */
    @PutMapping("/password")
    public Result<Void> changePassword(@AuthenticationPrincipal String username,
                                        @RequestBody Map<String, String> body) {
        AppUser user = current(username);
        String oldPwd = body.get("oldPassword");
        String newPwd = body.get("newPassword");
        if (oldPwd == null || oldPwd.isBlank() || newPwd == null || newPwd.isBlank()) {
            throw BizException.badRequest("请填写原密码和新密码");
        }
        if (newPwd.length() < 6) {
            throw BizException.badRequest("新密码至少 6 位");
        }
        if (!passwordEncoder.matches(oldPwd, user.getPassword())) {
            throw BizException.badRequest("原密码不正确");
        }
        user.setPassword(passwordEncoder.encode(newPwd));
        userRepository.save(user);
        return Result.ok(null);
    }

    /** 上传头像，成功返回最新用户信息 */
    @PostMapping("/avatar")
    public Result<UserVO> uploadAvatar(@AuthenticationPrincipal String username,
                                       @RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("请选择要上传的头像");
        }
        if (file.getSize() > MAX_SIZE) {
            throw BizException.badRequest("头像不能超过 2MB");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = original.contains(".")
                ? original.substring(original.lastIndexOf('.') + 1).toLowerCase() : "";
        if (!ALLOWED_EXT.contains(ext)) {
            throw BizException.badRequest("头像仅支持 jpg/jpeg/png/webp/gif 图片");
        }

        Path dir = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(dir);
        String fileName = "avatar-" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Files.copy(file.getInputStream(), dir.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);

        AppUser user = current(username);
        user.setAvatar("/uploads/" + fileName);
        userRepository.save(user);
        return Result.ok(UserVO.from(user));
    }

    /** 修改昵称与收货地址，成功返回最新用户信息 */
    @PutMapping("/profile")
    public Result<UserVO> updateProfile(@AuthenticationPrincipal String username,
                                        @Valid @RequestBody ProfileUpdateRequest request) {
        AppUser user = current(username);
        if (request.getNickname() != null && !request.getNickname().isBlank()) {
            user.setNickname(request.getNickname().trim());
        }
        userRepository.save(user);
        return Result.ok(UserVO.from(user));
    }

    private AppUser current(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> BizException.notFound("用户不存在"));
    }
}
