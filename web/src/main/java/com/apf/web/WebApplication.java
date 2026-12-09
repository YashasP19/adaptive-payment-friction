package com.apf.web;

import java.net.*;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

@SpringBootApplication
public class WebApplication {
    public static void main(String[] args) { SpringApplication.run(WebApplication.class, args); }

    @EventListener(ApplicationReadyEvent.class)
    void banner() throws SocketException {
        System.out.println("\n  Open on this laptop:  http://localhost:8080");
        for (var ni : Collections.list(NetworkInterface.getNetworkInterfaces()))
            for (var a : Collections.list(ni.getInetAddresses()))
                if (a instanceof Inet4Address && !a.isLoopbackAddress() && ni.isUp())
                    System.out.println("  Open on your phone (same Wi-Fi):  http://" + a.getHostAddress() + ":8080");
        System.out.println();
    }
}
