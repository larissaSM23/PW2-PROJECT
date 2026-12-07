import io.quarkus.logging.Log;
import io.quarkus.elytron.security.common.BcryptUtil;
import io.smallrye.jwt.build.Jwt;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/login")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class AuthResource {
    @POST
    public LoginResponse login(LoginRequest request){
        if (request == null || request.email() == null || request.password() == null) {
            throw new BadRequestException("Email e senha são obrigatórios");
        }

        User user = User.find("email", request.email()).firstResult();
        if(user == null || !BcryptUtil.matches(request.password(), user.passwordHash)){
            Log.warn("Tentativa de login mal sucedida");
            throw new WebApplicationException("Email ou senha inválidos", Response.Status.UNAUTHORIZED); 
        }

        String token = Jwt.issuer("bookstore-users").upn(user.email).subject(String.valueOf(user.id)).groups(user.role).expiresIn(7200).sign();
        
        Log.infof("Login realizado com sucesso para o usuário %d", user.id);
        return new LoginResponse(token);
    }
}