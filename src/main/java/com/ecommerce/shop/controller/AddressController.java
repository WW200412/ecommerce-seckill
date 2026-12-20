package com.ecommerce.shop.controller;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.entity.Address;
import com.ecommerce.shop.repository.AddressRepository;
import com.ecommerce.shop.security.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/address")
public class AddressController {

    private final AddressRepository addressRepository;
    private final CurrentUser currentUser;

    public AddressController(AddressRepository addressRepository, CurrentUser currentUser) {
        this.addressRepository = addressRepository;
        this.currentUser = currentUser;
    }

    @GetMapping
    public Result<List<Address>> list(@AuthenticationPrincipal String username) {
        Long userId = currentUser.id(username);
        return Result.ok(addressRepository.findByUserIdOrderByIsDefaultDescIdAsc(userId));
    }

    @PostMapping
    public Result<Address> add(@AuthenticationPrincipal String username, @RequestBody Address body) {
        Long userId = currentUser.id(username);
        validate(body);
        Address addr = new Address();
        addr.setUserId(userId);
        fill(addr, body);
        boolean first = addressRepository.findByUserIdOrderByIsDefaultDescIdAsc(userId).isEmpty();
        boolean asDefault = Boolean.TRUE.equals(body.getIsDefault()) || first;
        if (asDefault) {
            clearDefault(userId);
        }
        addr.setIsDefault(asDefault);
        return Result.ok(addressRepository.save(addr));
    }

    @PutMapping("/{id}")
    public Result<Address> update(@AuthenticationPrincipal String username, @PathVariable Long id,
                          @RequestBody Address body) {
        Long userId = currentUser.id(username);
        validate(body);
        Address addr = addressRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> BizException.notFound("地址不存在"));
        fill(addr, body);
        if (Boolean.TRUE.equals(body.getIsDefault())) {
            clearDefault(userId);
            addr.setIsDefault(true);
        }
        return Result.ok(addressRepository.save(addr));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@AuthenticationPrincipal String username, @PathVariable Long id) {
        Long userId = currentUser.id(username);
        Address addr = addressRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> BizException.notFound("地址不存在"));
        boolean wasDefault = Boolean.TRUE.equals(addr.getIsDefault());
        addressRepository.delete(addr);
        if (wasDefault) {
            List<Address> rest = addressRepository.findByUserIdOrderByIsDefaultDescIdAsc(userId);
            if (!rest.isEmpty()) {
                rest.get(0).setIsDefault(true);
                addressRepository.save(rest.get(0));
            }
        }
        return Result.ok();
    }

    @PutMapping("/{id}/default")
    public Result<Address> setDefault(@AuthenticationPrincipal String username, @PathVariable Long id) {
        Long userId = currentUser.id(username);
        Address addr = addressRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> BizException.notFound("地址不存在"));
        clearDefault(userId);
        addr.setIsDefault(true);
        return Result.ok(addressRepository.save(addr));
    }

    private void validate(Address body) {
        if (isBlank(body.getReceiver()) || isBlank(body.getPhone()) || isBlank(body.getDetail())) {
            throw BizException.badRequest("收货人、手机号、详细地址不能为空");
        }
    }

    private void fill(Address addr, Address body) {
        addr.setReceiver(body.getReceiver());
        addr.setPhone(body.getPhone());
        addr.setRegion(body.getRegion());
        addr.setDetail(body.getDetail());
    }

    private void clearDefault(Long userId) {
        List<Address> all = addressRepository.findByUserIdOrderByIsDefaultDescIdAsc(userId);
        for (Address a : all) {
            if (Boolean.TRUE.equals(a.getIsDefault())) {
                a.setIsDefault(false);
                addressRepository.save(a);
            }
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
