package com.biblioteca.api_sistema_biblioteca.controller;

import com.biblioteca.api_sistema_biblioteca.dto.CreateBookRequest;
import com.biblioteca.api_sistema_biblioteca.model.Book;
import com.biblioteca.api_sistema_biblioteca.service.BookService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@RestController
@RequestMapping("/api/books")
@SecurityRequirement(name = "bearerAuth")
// Todas las operaciones usan el usuario autenticado (username del token JWT, guardado en el
// SecurityContext por JwtAuthenticationFilter). Cada usuario solo ve y modifica sus propios libros.
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    public ResponseEntity<Page<Book>> getAllBooks(
            @RequestParam(required = false) String title, // 💡 Nuevo parámetro opcional
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "5") @Min(1) @Max(100) int size,
            @AuthenticationPrincipal String username) {

        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        Page<Book> books = bookService.getAllBooks(title, username, pageable);
        return ResponseEntity.ok(books);
    }
    @GetMapping("/{id}")
    public ResponseEntity<Book> getBookById(@PathVariable Long id, @AuthenticationPrincipal String username) {
        Book book = bookService.getBookById(id, username);
        return ResponseEntity.ok(book);
    }

    @PostMapping // Le dice a Spring que intercepte las peticiones HTTP POST a /api/books
    public Book createBook(@Valid @RequestBody CreateBookRequest request,
                           @AuthenticationPrincipal String username) {
        return bookService.addBook(request, username);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBook(@PathVariable Long id, @AuthenticationPrincipal String username) {
        bookService.deleteById(id, username);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}")
    public ResponseEntity<Book> updateBook(@PathVariable Long id, @Valid @RequestBody CreateBookRequest request,
                                           @AuthenticationPrincipal String username) {
        Book updatedBook = bookService.updateBook(id, request, username);
        return ResponseEntity.ok(updatedBook);
    }
}
