import java.util.List;

import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

@Path("/books")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class BookResource {
    @POST
    @Transactional
    public Book create(Book book){
        book.persist();
        return book;
    }

    @GET
    public List<Book> list(){
        return Book.listAll();
    }

    
}