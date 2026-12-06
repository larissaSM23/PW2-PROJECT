import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User extends PanacheEntity{
    public String name;

    @Column(unique = true)
    public String email;
    public String passwordHash;
    public String role; 
}