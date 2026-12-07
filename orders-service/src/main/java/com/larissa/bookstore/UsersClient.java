package com.larissa.bookstore;
import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

@RegisterRestClient(configKey = "users-api", baseUri = "http://localhost:8082")
@RegisterClientHeaders
@Path("/users")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public interface UsersClient {
    @GET
    @Path("/{id}")
    UserDto findById(@PathParam("id") Long id);

    record UserDto(Long id, String name, String email, String role){}
}