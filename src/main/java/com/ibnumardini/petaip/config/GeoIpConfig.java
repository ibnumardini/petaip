package com.ibnumardini.petaip.config;

import com.maxmind.geoip2.DatabaseReader;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;

import java.io.File;
import java.io.IOException;

@Configuration
public class GeoIpConfig {

    @Bean
    public DatabaseReader cityDatabaseReader() throws IOException {
        File database = new File("dbip/dbip-city-lite-2026-12.mmdb");
        return new DatabaseReader.Builder(database).build();
    }
}
