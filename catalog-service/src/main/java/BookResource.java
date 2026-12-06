import java.util.List;

import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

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
    public List<Book> list(@QueryParam ("title") String title, @QueryParam ("author") String author, @QueryParam ("category") String category){
        if(category != null){
            return Book.list("category", category);
        }

        if(title != null){
            return Book.list("lower(title) like ?1", "%" + title.toLowerCase() + "%");
        }
        
        if(author != null){
            return Book.list("lower(author) like ?1", "%" + author.toLowerCase() + "%");
        }

        return Book.listAll();
    }

    @GET
    @Path("/{id}")
    public Book findById(@PathParam("id") Long id){
        Book book = Book.findById(id);
        if(book == null){
            throw new NotFoundException("Livro não encontrado: " + id);
        }
        return book;
    }

    @PUT
    @Path("/{id}")
    @Transactional
    public Book update(@PathParam("id") Long id, Book newData){
        Book book = Book.findById(id);
        if(book == null){
            throw new NotFoundException("Livro não encontrado: " + id);
        }

        book.setTitle(newData.getTitle());
        book.setAuthor(newData.getAuthor());
        book.setDescription(newData.getDescription());
        book.setCategory(newData.getCategory());
        book.setPrice(newData.getPrice());
        book.setStock(newData.getStock());
        return book;
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    public void delete(@PathParam("id") Long id){
        boolean deleted = Book.deleteById(id);
        if(!deleted){
            throw new NotFoundException("Livro não encontrado: " + id);
        }
    }

    @PATCH
    @Path("/{id}/stock")
    @Transactional
    public Book updateStock(@PathParam("id") Long id, StockUpdate update){
        Book book = Book.findById(id);
        if(book == null){
            throw new NotFoundException("Livro não encontrado: " + id);
        }

        int newStock = book.getStock() + update.delta();
        if(newStock < 0){
            throw new WebApplicationException("Estoque insuficiente", Response.Status.CONFLICT);
        }

        book.setStock(newStock);
        return book;
    }
}