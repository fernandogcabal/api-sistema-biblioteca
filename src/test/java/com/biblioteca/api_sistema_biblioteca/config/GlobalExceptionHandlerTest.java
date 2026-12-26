package com.biblioteca.api_sistema_biblioteca.config;

import com.biblioteca.api_sistema_biblioteca.controller.BookController;
import com.biblioteca.api_sistema_biblioteca.controller.UserController;
import com.biblioteca.api_sistema_biblioteca.dto.LoginRequest;
import com.biblioteca.api_sistema_biblioteca.model.Book;
import com.biblioteca.api_sistema_biblioteca.service.BookService;
import com.biblioteca.api_sistema_biblioteca.service.JwtService;
import com.biblioteca.api_sistema_biblioteca.service.UserService;
import com.biblioteca.api_sistema_biblioteca.dto.CreateBookRequest;
import com.biblioteca.api_sistema_biblioteca.dto.UserRegisterRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifica que GlobalExceptionHandler convierte cada excepción en el status HTTP
 * y el cuerpo JSON correctos.
 *
 * @WebMvcTest arranca solo la capa web (controllers, @RestControllerAdvice, filtros),
 * sin base de datos. Los servicios son mocks: cada test decide qué excepción lanzan.
 * Se importa la SecurityConfig real para probar también que los errores de peticiones
 * anónimas (login) no terminan en 403.
 */
@WebMvcTest(controllers = {BookController.class, UserController.class})
@Import(SecurityConfig.class)
class GlobalExceptionHandlerTest {

    private static final String TOKEN = "fake-token";
    private static final String AUTH_HEADER = "Bearer " + TOKEN;

    private static final String VALID_BOOK_JSON = """
            {"title":"T","author":"A","isbn":"1234567890",
             "readingStatus":"READING","format":"EBOOK","available":true}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private UserService userService;

    // JwtAuthenticationFilter depende de JwtService: lo simulamos para controlar la autenticación.
    @MockitoBean
    private JwtService jwtService;

    // @EnableJpaAuditing en la clase principal necesita este bean, que @WebMvcTest no crea.
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    @BeforeEach
    void setUp() {
        // Cualquier petición con "Authorization: Bearer fake-token" queda autenticada como "testuser".
        when(jwtService.extractUsername(TOKEN)).thenReturn("testuser");
        when(jwtService.isTokenValid(TOKEN, "testuser")).thenReturn(true);
    }

    // ---------- 400 Bad Request ----------

    @Test
    void nonNumericPathId_returns400() throws Exception {
        mockMvc.perform(get("/api/books/abc").header("Authorization", AUTH_HEADER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("El parámetro 'id' debe ser de tipo Long"));

        verify(bookService, never()).getBookById(anyLong(), any());
    }

    @Test
    void malformedJson_onAnonymousLogin_returns400() throws Exception {
        mockMvc.perform(post("/api/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("El cuerpo de la petición no es válido o está mal formado"));
    }

    @Test
    void nullPassword_onAnonymousLogin_returns400() throws Exception {
        when(userService.loginUser(any(LoginRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is required"));

        mockMvc.perform(post("/api/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"password\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Password is required"));
    }

    @Test
    void bodyValidationError_returns400WithFieldMessages() throws Exception {
        mockMvc.perform(post("/api/books")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"author\":\"A\",\"isbn\":\"1234567890\","
                                + "\"readingStatus\":\"READING\",\"format\":\"EBOOK\",\"available\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validación Fallida"))
                .andExpect(jsonPath("$.messages.title[0]").value("El título no puede estar vacío."));
    }

    @Test
    void illegalArgument_returns400() throws Exception {
        when(bookService.addBook(any(CreateBookRequest.class), any()))
                .thenThrow(new IllegalArgumentException("No enum constant READ"));

        mockMvc.perform(post("/api/books")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BOOK_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("No enum constant READ"));
    }

    // ---------- 401 / 404 / 409 ----------

    @Test
    void badCredentials_onAnonymousLogin_returns401() throws Exception {
        when(userService.loginUser(any(LoginRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        mockMvc.perform(post("/api/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    void missingBook_returns404() throws Exception {
        when(bookService.getBookById(999L, "testuser"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Error: El libro con ID 999 no existe"));

        mockMvc.perform(get("/api/books/999").header("Authorization", AUTH_HEADER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Error: El libro con ID 999 no existe"));
    }

    @Test
    void duplicateValue_onAnonymousRegister_returns409WithoutSqlDetails() throws Exception {
        when(userService.registerUser(any(UserRegisterRequest.class)))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint \"users_username_key\""));

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"email\":\"t@example.com\",\"password\":\"x\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("El recurso entra en conflicto con datos existentes (valor duplicado)"));
    }

    // ---------- 500 fallback ----------

    @Test
    void unexpectedRuntimeException_onAnonymousLogin_returns500Not403() throws Exception {
        when(userService.loginUser(any(LoginRequest.class)))
                .thenThrow(new NullPointerException("boom"));

        mockMvc.perform(post("/api/users/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"password\":\"x\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Error en el Servidor"));
    }

    @Test
    void unexpectedRuntimeException_onUpdate_returns500() throws Exception {
        when(bookService.updateBook(anyLong(), any(CreateBookRequest.class), any()))
                .thenThrow(new RuntimeException("boom"));

        mockMvc.perform(put("/api/books/1")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BOOK_JSON))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("boom"));
    }

    // ---------- Caso feliz y seguridad (control) ----------

    @Test
    void bookWithoutAvailableField_isAccepted() throws Exception {
        when(bookService.addBook(any(CreateBookRequest.class), any()))
                .thenReturn(Book.builder().id(1L).title("T").available(true).build());

        mockMvc.perform(post("/api/books")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"1234567890\","
                                + "\"readingStatus\":\"READING\",\"format\":\"EBOOK\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void existingBook_returns200() throws Exception {
        when(bookService.getBookById(1L, "testuser")).thenReturn(Book.builder().id(1L).title("Test Book").build());

        mockMvc.perform(get("/api/books/1").header("Authorization", AUTH_HEADER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Test Book"));
    }

    @Test
    void protectedEndpoint_withoutToken_isRejected() throws Exception {
        mockMvc.perform(get("/api/books/1"))
                .andExpect(status().isForbidden());

        verify(bookService, never()).getBookById(anyLong(), any());
    }

    // ---------- Propiedad: el usuario sale del token, no del body ----------

    @Test
    void createBook_usesUsernameFromToken_andIgnoresUserIdInBody() throws Exception {
        when(bookService.addBook(any(CreateBookRequest.class), eq("testuser")))
                .thenReturn(Book.builder().id(1L).title("T").available(true).build());

        // Un cliente antiguo (o malicioso) que todavía envía userId: se ignora y no rompe la petición.
        mockMvc.perform(post("/api/books")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"T\",\"author\":\"A\",\"isbn\":\"1234567890\","
                                + "\"readingStatus\":\"READING\",\"format\":\"EBOOK\",\"userId\":2}"))
                .andExpect(status().isOk());

        verify(bookService).addBook(any(CreateBookRequest.class), eq("testuser"));
    }

    @Test
    void listBooks_passesUsernameFromToken() throws Exception {
        when(bookService.getAllBooks(any(), eq("testuser"), any()))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/books").header("Authorization", AUTH_HEADER))
                .andExpect(status().isOk());

        verify(bookService).getAllBooks(any(), eq("testuser"), any());
    }

    @Test
    void deleteOtherUsersBook_returns404() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Error: El libro con ID 7 no existe"))
                .when(bookService).deleteById(7L, "testuser");

        mockMvc.perform(delete("/api/books/7").header("Authorization", AUTH_HEADER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Error: El libro con ID 7 no existe"));
    }
}
