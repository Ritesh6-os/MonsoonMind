package com.monsoonmind.web;

import com.monsoonmind.domain.Role;
import com.monsoonmind.domain.User;

/** What the browser is allowed to know about a user: never the password hash. */
public record UserResponse(Long id, String name, Role role) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getName(), u.getRole());
    }
}