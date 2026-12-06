import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Entity;

@Entity
public class Address extends PanacheEntity{
    public Long userId;
    public String street;
    public String number;
    public String city;
    public String state;
    public String zipCode;
}