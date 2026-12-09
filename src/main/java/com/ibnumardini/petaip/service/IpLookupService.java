package com.ibnumardini.petaip.service;

import com.maxmind.geoip2.model.CityResponse;
import com.ibnumardini.petaip.dto.IpLocationResponse;
import com.maxmind.geoip2.DatabaseReader;
import com.maxmind.geoip2.exception.GeoIp2Exception;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.InetAddress;

@Service
public class IpLookupService {

    private final DatabaseReader cityDatabaseReader;

    public IpLookupService(DatabaseReader cityDatabaseReader) {
        this.cityDatabaseReader = cityDatabaseReader;
    }

    public IpLocationResponse lookup(String ip) throws IOException, GeoIp2Exception {
        InetAddress ipAddress = InetAddress.getByName(ip);
        CityResponse response = cityDatabaseReader.city(ipAddress);

        return new IpLocationResponse(
                ip,
                response.country().isoCode(),
                response.country().name(),
                response.city().name(),
                response.location().latitude(),
                response.location().longitude()
        );
    }
}
