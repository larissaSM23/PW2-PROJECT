package com.larissa.bookstore;
import java.util.List;

public record OrderRequest(Long userId, List<Item> items){
    public record Item(Long bookId, int quantity){}
}