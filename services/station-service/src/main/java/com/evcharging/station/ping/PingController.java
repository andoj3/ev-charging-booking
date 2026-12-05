package com.evcharging.station.ping;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PingController {

    private static final String SERVICE = "station";
    private static final String VERSION = "0.1.0";

    @GetMapping("/api/stations/ping")
    public PingResponse ping() {
        return new PingResponse(SERVICE, VERSION, Instant.now().toString());
    }

    public record PingResponse(String service, String version, String time) {
    }
}
