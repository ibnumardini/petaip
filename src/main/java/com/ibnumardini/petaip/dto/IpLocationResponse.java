package com.ibnumardini.petaip.dto;

public record IpLocationResponse(
    String ip,
    String countryCode,
    String countryName,
    String city,
    Double latitude,
    Double longitude
) {
    
}
