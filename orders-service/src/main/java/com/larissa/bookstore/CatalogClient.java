package com.larissa.bookstore;

import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import io.smallrye.jwt.build.Jwt;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

@RegisterRestClient(configKey = "catalog-api", baseUri = "http://localhost:8081")
@Path("/books")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public interface CatalogClient {
    @GET
    @Path("/{id}")
    BookDto findById(@PathParam("id") Long id);

    @PATCH
    @Path("/{id}/stock")
    @ClientHeaderParam(name = "Authorization", value = "{serviceToken}")
    BookDto updateStock(@PathParam("id") Long id, StockUpdate update);

    default String serviceToken() {
        String token = Jwt.issuer("bookstore-users")
                .subject("orders-service")
                .groups("SERVICE")
                .expiresIn(60)
                .sign();
        return "Bearer " + token;
    }

    record BookDto(Long id, String title, long price, int stock){}
    record StockUpdate(int delta){}
}