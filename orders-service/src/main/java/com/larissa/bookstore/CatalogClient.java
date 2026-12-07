package com.larissa.bookstore;
import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

@RegisterRestClient(configKey = "catalog-api", baseUri = "http://localhost:8081")
@RegisterClientHeaders
@Path("/books")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public interface CatalogClient {
    @GET
    @Path("/{id}")
    BookDto findById(@PathParam("id") Long id);

    @PATCH
    @Path("/{id}/stock")
    BookDto updateStock(@PathParam("id") Long id, StockUpdate update);

    record BookDto(Long id, String title, long price, int stock){}
    record StockUpdate(int delta){}
}