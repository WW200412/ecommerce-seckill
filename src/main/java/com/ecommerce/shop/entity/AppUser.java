package com.ecommerce.shop.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** 系统用户，密码始终以 BCrypt 密文存储 */
@Entity
@Table(name = "t_user", uniqueConstraints = @UniqueConstraint(columnNames = "username"))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AppUser implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(nullable = false, length = 100)
    private String password;

    @Column(length = 64)
    private String nickname;

    /** USER / ADMIN */
    @Column(nullable = false, length = 20)
    private String role;

    /** 头像地址（/uploads/xxx） */
    @Column(length = 255)
    private String avatar;

    /** 默认收货地址 */
    @Column(length = 255)
    private String address;
}
