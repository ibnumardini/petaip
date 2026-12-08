package com.ibnumardini.petaip.controller;

import com.ibnumardini.petaip.dto.IpLocationResponse;
import com.ibnumardini.petaip.service.IpLookupService;

import com.maxmind.geoip2.exception.GeoIp2Exception;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api/ip-lookup")
public class IpLookupController {
    private final IpLookupService ipLookupService;

    public IpLookupController(IpLookupService ipLookupService) {
        this.ipLookupService = ipLookupService;
    }

    @GetMapping("/{ip}")
    public IpLocationResponse lookup(@PathVariable String ip) throws IOException, GeoIp2Exception {
        return ipLookupService.lookup(ip);
    }
}
