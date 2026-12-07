import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class AdminSeeder {
    @Transactional
    void onStart(@Observes StartupEvent event) {
        if (User.count("email", "admin@bookstore.com") == 0) {
            User admin = new User();
            admin.name = "Admin";
            admin.email = "admin@bookstore.com";
            admin.passwordHash = BcryptUtil.bcryptHash("admin123");
            admin.role = "ADMIN";
            admin.persist();
            Log.info("Usuário admin criado");
        }
    }
}