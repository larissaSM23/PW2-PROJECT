import java.util.List;

import io.quarkus.logging.Log;
import io.quarkus.elytron.security.common.BcryptUtil;
import jakarta.annotation.security.RolesAllowed;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/users")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class UserResource {
    @POST
    @Transactional
    public Response create(UserRequest request){
        if(User.count("email", request.email()) > 0){
            throw new WebApplicationException("Email já registrado", Response.Status.CONFLICT);
        }

        User user = new User();
        user.name = request.name();
        user.email = request.email();
        user.passwordHash = BcryptUtil.bcryptHash(request.password());
        user.role = "CUSTOMER";
        user.persist();

        Log.infof("Usuário criado: id=%d", user.id);
        return Response.status(Response.Status.CREATED).entity(toResponse(user)).build();
    }

    @GET
    @Path("/{id}")
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public UserResponse findById(@PathParam("id") Long id){
        User user = User.findById(id);
        if(user == null){
            throw new NotFoundException("Usuário não encontrado: " + id);
        }
        return toResponse(user);
    }

    @PUT
    @Path("/{id}")
    @Transactional
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public UserResponse update(@PathParam("id") Long id, UserRequest request){
        User user = User.findById(id);
        if(user == null){
            throw new NotFoundException("Usuário não encontrado: " + id);
        }

        user.name = request.name();
        user.email = request.email();
        return toResponse(user);
    }

    @POST
    @Path("/{id}/addresses")
    @Transactional
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public Response addAddress(@PathParam("id") Long id, Address address){
        if(User.findById(id) == null){
            throw new NotFoundException("Usuário não encontrado: " + id);
        }

        address.userId = id;
        address.persist();

        Log.infof("Endereço adicionado ao usuário %d", id);
        return Response.status(Response.Status.CREATED).entity(address).build();
    }

    @GET
    @Path("/{id}/addresses")
    @RolesAllowed({"CUSTOMER", "ADMIN"})
    public List<Address> listAddresses(@PathParam("id") Long id){
        if(User.findById(id) == null){
            throw new NotFoundException("Usuário não encontrado: " + id);
        }

        return Address.list("userId", id);
    }

    private UserResponse toResponse(User user){
        return new UserResponse(user.id, user.name, user.email, user.role);
    }
}