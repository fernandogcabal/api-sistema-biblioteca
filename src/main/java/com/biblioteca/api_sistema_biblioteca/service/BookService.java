package com.biblioteca.api_sistema_biblioteca.service;

import com.biblioteca.api_sistema_biblioteca.dto.CreateBookRequest;
import com.biblioteca.api_sistema_biblioteca.model.Book;
import com.biblioteca.api_sistema_biblioteca.model.User;
import com.biblioteca.api_sistema_biblioteca.model.enums.BookFormat;       // 💡 Importación añadida
import com.biblioteca.api_sistema_biblioteca.model.enums.ReadingStatus;    // 💡 Importación añadida
import com.biblioteca.api_sistema_biblioteca.repository.BookRepository;
import com.biblioteca.api_sistema_biblioteca.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookService {

    private final BookRepository bookRepository;
    private final UserRepository userRepository;

    public BookService(BookRepository bookRepository, UserRepository userRepository) {
        this.bookRepository = bookRepository;
        this.userRepository = userRepository;
    }

    // Solo devuelve los libros del usuario autenticado (username sale del token JWT).
    public Page<Book> getAllBooks(String title, String username, Pageable pageable) {
        String normalizedTitle = title == null ? null : title.trim();
        if (normalizedTitle != null && !normalizedTitle.isEmpty()) {
            return bookRepository.findByUserUsernameAndTitleContainingIgnoreCase(username, normalizedTitle, pageable);
        }
        return bookRepository.findByUserUsername(username, pageable);
    }

    public Book getBookById(Long id, String username) {
        return findOwnedBook(id, username);
    }

    public Book addBook(CreateBookRequest request, String username) {
        User owner = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Error: El usuario del token no existe."));

        // 💡 Corregido usando .valueOf() para convertir de String a Enum
        Book bookEntity = Book.builder()
                .title(request.getTitle())
                .author(request.getAuthor())
                .isbn(request.getIsbn())
                .readingStatus(ReadingStatus.valueOf(request.getReadingStatus()))
                .format(BookFormat.valueOf(request.getFormat()))
                .available(request.getAvailable() == null || request.getAvailable()) // por defecto: disponible
                .user(owner)
                .build();

        return bookRepository.save(bookEntity);
    }

    public void deleteById(Long id, String username) {
        Book book = findOwnedBook(id, username);
        bookRepository.delete(book);
    }

    public Book updateBook(Long id, CreateBookRequest request, String username) {
        Book existingBook = findOwnedBook(id, username);

        existingBook.setTitle(request.getTitle());
        existingBook.setAuthor(request.getAuthor());
        existingBook.setIsbn(request.getIsbn());
        existingBook.setReadingStatus(ReadingStatus.valueOf(request.getReadingStatus())); // Converte String -> Enum
        existingBook.setFormat(BookFormat.valueOf(request.getFormat()));                 // Converte String -> Enum
        if (request.getAvailable() != null) { // si no se envía, se conserva el valor actual
            existingBook.setAvailable(request.getAvailable());
        }
        // El dueño no cambia nunca en una actualización.

        return bookRepository.save(existingBook);
    }

    // Busca el libro solo entre los del usuario. Si existe pero es de otro usuario, también da 404:
    // así no se revela que ese ID existe.
    private Book findOwnedBook(Long id, String username) {
        return bookRepository.findByIdAndUserUsername(id, username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Error: El libro con ID " + id + " no existe"));
    }
}
