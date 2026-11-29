package com.monsoonmind.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.monsoonmind.domain.Role;
import com.monsoonmind.domain.User;
import com.monsoonmind.repository.UserRepository;

/** Creates the 3 demo accounts the first time the app starts on an empty database. */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;

    // Set mm.seed.demo-users=false in application.properties to switch this off (e.g. for a real deployment)
    @Value("${mm.seed.demo-users:true}")
    private boolean seedDemoUsers;

    public DataSeeder(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        if (!seedDemoUsers || users.count() > 0) {
            return;
        }
        add("Asha Citizen", "citizen@demo.city", Role.CITIZEN);
        add("Omar Official", "official@demo.city", Role.OFFICIAL);
        add("Priya Admin", "admin@demo.city", Role.ADMIN);
        log.info("Created 3 demo users (password: demo1234). For demos only.");
    }

    private void add(String name, String email, Role role) {
        User u = new User();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(encoder.encode("demo1234"));
        u.setRole(role);
        users.save(u);
    }
}