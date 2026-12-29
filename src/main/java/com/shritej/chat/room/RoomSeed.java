package com.shritej.chat.room;

import java.util.List;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Default rooms so a fresh install is usable immediately. Idempotent. */
@Configuration
public class RoomSeed {
    @Bean
    ApplicationRunner seedRooms(RoomRepository rooms) {
        return args -> {
            for (String n : List.of("general", "random", "help"))
                if (!rooms.existsByNameIgnoreCase(n)) rooms.save(new Room(n, "system"));
        };
    }
}
