import java.util.List;

import org.eclipse.microprofile.jwt.JsonWebToken;
import jakarta.inject.Inject;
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
    @Inject
    JsonWebToken jwt;

    private boolean isAdmin() {
        return jwt.getGroups().contains("ADMIN");
    }

    private boolean isOwner(Long userId) {
        return jwt.getSubject().equals(String.valueOf(userId));
    }

    @POST
    @Transactional
    public Response create(UserRequest request){
        if (request == null || request.name() == null || request.name().isBlank() || request.email() == null || request.email().isBlank() || request.password() == null || request.password().isBlank()) {
            throw new BadRequestException("Nome, e-mail e senha são obrigatórios");
        }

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

        if (!isAdmin() && !isOwner(id)) {
            throw new ForbiddenException("Você não tem permissão para acessar este usuário");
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

        if (!isAdmin() && !isOwner(id)) {
            throw new ForbiddenException("Você não tem permissão para acessar este usuário");
        }

        if (request == null || request.name() == null || request.name().isBlank() || request.email() == null || request.email().isBlank()) {
            throw new BadRequestException("Nome e e-mail são obrigatórios");
        }

        if (!user.email.equals(request.email()) && User.count("email", request.email()) > 0) {
            throw new WebApplicationException("Email já registrado", Response.Status.CONFLICT);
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

        if (!isAdmin() && !isOwner(id)) {
            throw new ForbiddenException("Você não tem permissão para acessar este usuário");
        }

        if (address == null || address.street == null || address.street.isBlank() || address.city == null || address.city.isBlank() || address.state == null || address.state.isBlank() || address.zipCode == null || address.zipCode.isBlank()) {
            throw new BadRequestException("Rua, cidade, estado e CEP são obrigatórios");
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

        if (!isAdmin() && !isOwner(id)) {
            throw new ForbiddenException("Você não tem permissão para acessar este usuário");
        }

        return Address.list("userId", id);
    }

    private UserResponse toResponse(User user){
        return new UserResponse(user.id, user.name, user.email, user.role);
    }
}