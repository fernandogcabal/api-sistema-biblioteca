package com.biblioteca.api_sistema_biblioteca.service;

import com.biblioteca.api_sistema_biblioteca.dto.CreateBookRequest;
import com.biblioteca.api_sistema_biblioteca.model.Book;
import com.biblioteca.api_sistema_biblioteca.model.User;
import com.biblioteca.api_sistema_biblioteca.model.enums.BookFormat;
import com.biblioteca.api_sistema_biblioteca.model.enums.ReadingStatus;
import com.biblioteca.api_sistema_biblioteca.repository.BookRepository;
import com.biblioteca.api_sistema_biblioteca.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    private static final String USERNAME = "testuser";

    @Mock
    private BookRepository bookRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private BookService bookService;

    private User testUser;
    private Book testBook;
    private CreateBookRequest createBookRequest;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id(1L)
                .username(USERNAME)
                .email("test@example.com")
                .passwordHash("$2a$10$hashedpassword")
                .build();

        testBook = Book.builder()
                .id(1L)
                .title("Test Book")
                .author("Test Author")
                .isbn("978-3-16-148410-0")
                .readingStatus(ReadingStatus.READING)
                .format(BookFormat.PHYSICAL)
                .available(true)
                .user(testUser)
                .build();

        createBookRequest = new CreateBookRequest();
        createBookRequest.setTitle("Test Book");
        createBookRequest.setAuthor("Test Author");
        createBookRequest.setIsbn("978-3-16-148410-0");
        createBookRequest.setReadingStatus(ReadingStatus.READING.name());
        createBookRequest.setFormat(BookFormat.PHYSICAL.name());
        createBookRequest.setAvailable(true);
    }

    // ---------- getAllBooks: solo los libros del usuario ----------

    @Test
    void testGetAllBooks_ReturnsOnlyOwnBooks() {
        Pageable pageable = PageRequest.of(0, 10);
        when(bookRepository.findByUserUsername(USERNAME, pageable))
                .thenReturn(new PageImpl<>(List.of(testBook), pageable, 1));

        Page<Book> result = bookService.getAllBooks(null, USERNAME, pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals("Test Book", result.getContent().get(0).getTitle());
        verify(bookRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void testGetAllBooks_EmptyPage() {
        Pageable pageable = PageRequest.of(0, 10);
        when(bookRepository.findByUserUsername(USERNAME, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        Page<Book> result = bookService.getAllBooks(null, USERNAME, pageable);

        assertEquals(0, result.getTotalElements());
    }

    @Test
    void testGetAllBooks_WithTitle_FiltersByOwnerAndTitle() {
        Pageable pageable = PageRequest.of(0, 10);
        when(bookRepository.findByUserUsernameAndTitleContainingIgnoreCase(USERNAME, "Test", pageable))
                .thenReturn(new PageImpl<>(List.of(testBook), pageable, 1));

        Page<Book> result = bookService.getAllBooks("  Test  ", USERNAME, pageable);

        assertEquals(1, result.getTotalElements());
    }

    @Test
    void testGetAllBooks_BlankTitle_ReturnsAllOwnBooks() {
        Pageable pageable = PageRequest.of(0, 10);
        when(bookRepository.findByUserUsername(USERNAME, pageable))
                .thenReturn(new PageImpl<>(List.of(testBook), pageable, 1));

        bookService.getAllBooks("   ", USERNAME, pageable);

        verify(bookRepository).findByUserUsername(USERNAME, pageable);
    }

    // ---------- getBookById ----------

    @Test
    void testGetBookById_Success() {
        when(bookRepository.findByIdAndUserUsername(1L, USERNAME)).thenReturn(Optional.of(testBook));

        Book result = bookService.getBookById(1L, USERNAME);

        assertEquals("Test Book", result.getTitle());
    }

    @Test
    void testGetBookById_NotFound() {
        when(bookRepository.findByIdAndUserUsername(999L, USERNAME)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> bookService.getBookById(999L, USERNAME));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertTrue(ex.getReason().contains("El libro con ID 999"));
    }

    @Test
    void testGetBookById_OtherUsersBook_Returns404() {
        // El libro 1 existe pero es de testuser: la consulta filtrada por "otheruser" no lo encuentra.
        when(bookRepository.findByIdAndUserUsername(1L, "otheruser")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> bookService.getBookById(1L, "otheruser"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(bookRepository, never()).findById(anyLong());
    }

    // ---------- addBook: el dueño sale del token ----------

    @Test
    void testAddBook_Success_OwnerIsAuthenticatedUser() {
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(testUser));
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        Book result = bookService.addBook(createBookRequest, USERNAME);

        assertEquals("Test Book", result.getTitle());
        assertEquals("Test Author", result.getAuthor());
        assertEquals("978-3-16-148410-0", result.getIsbn());
        assertSame(testUser, result.getUser());
    }

    @Test
    void testAddBook_AvailableNotSent_DefaultsToTrue() {
        createBookRequest.setAvailable(null);
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(testUser));
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        Book result = bookService.addBook(createBookRequest, USERNAME);

        assertTrue(result.isAvailable());
    }

    @Test
    void testAddBook_AvailableFalse_IsKept() {
        createBookRequest.setAvailable(false);
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(testUser));
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        Book result = bookService.addBook(createBookRequest, USERNAME);

        assertFalse(result.isAvailable());
    }

    @Test
    void testAddBook_TokenUserNoLongerExists_Returns401() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> bookService.addBook(createBookRequest, "ghost"));

        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
        verify(bookRepository, never()).save(any(Book.class));
    }

    // ---------- updateBook ----------

    @Test
    void testUpdateBook_Success_OwnerDoesNotChange() {
        CreateBookRequest updateRequest = new CreateBookRequest();
        updateRequest.setTitle("Updated Title");
        updateRequest.setAuthor("Updated Author");
        updateRequest.setIsbn("978-0-12-345678-9");
        updateRequest.setReadingStatus(ReadingStatus.COMPLETED.name());
        updateRequest.setFormat(BookFormat.EBOOK.name());
        updateRequest.setAvailable(false);

        when(bookRepository.findByIdAndUserUsername(1L, USERNAME)).thenReturn(Optional.of(testBook));
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        Book result = bookService.updateBook(1L, updateRequest, USERNAME);

        assertEquals("Updated Title", result.getTitle());
        assertEquals("Updated Author", result.getAuthor());
        assertEquals("978-0-12-345678-9", result.getIsbn());
        assertEquals(ReadingStatus.COMPLETED, result.getReadingStatus());
        assertEquals(BookFormat.EBOOK, result.getFormat());
        assertFalse(result.isAvailable());
        assertSame(testUser, result.getUser());
    }

    @Test
    void testUpdateBook_AvailableNotSent_KeepsCurrentValue() {
        testBook.setAvailable(false);
        createBookRequest.setAvailable(null);
        when(bookRepository.findByIdAndUserUsername(1L, USERNAME)).thenReturn(Optional.of(testBook));
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));

        Book result = bookService.updateBook(1L, createBookRequest, USERNAME);

        assertFalse(result.isAvailable());
    }

    @Test
    void testUpdateBook_BookNotFound() {
        when(bookRepository.findByIdAndUserUsername(999L, USERNAME)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> bookService.updateBook(999L, createBookRequest, USERNAME));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertTrue(ex.getReason().contains("El libro con ID 999"));
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void testUpdateBook_OtherUsersBook_Returns404AndDoesNotSave() {
        when(bookRepository.findByIdAndUserUsername(1L, "otheruser")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> bookService.updateBook(1L, createBookRequest, "otheruser"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(bookRepository, never()).save(any(Book.class));
    }

    // ---------- deleteById ----------

    @Test
    void testDeleteBook_Success() {
        when(bookRepository.findByIdAndUserUsername(1L, USERNAME)).thenReturn(Optional.of(testBook));

        bookService.deleteById(1L, USERNAME);

        verify(bookRepository).delete(testBook);
    }

    @Test
    void testDeleteBook_NotFound_Returns404() {
        when(bookRepository.findByIdAndUserUsername(999L, USERNAME)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> bookService.deleteById(999L, USERNAME));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(bookRepository, never()).delete(any(Book.class));
    }

    @Test
    void testDeleteBook_OtherUsersBook_Returns404AndDoesNotDelete() {
        when(bookRepository.findByIdAndUserUsername(1L, "otheruser")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> bookService.deleteById(1L, "otheruser"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(bookRepository, never()).delete(any(Book.class));
    }
}
