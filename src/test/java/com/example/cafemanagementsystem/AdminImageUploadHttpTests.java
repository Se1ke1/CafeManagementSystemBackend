package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:image-upload;MODE=MySQL;NON_KEYWORDS=USER",
        "cafe.image.bucket=test-images", "cafe.image.prefix=catalog/local/test",
        "cafe.image.region=us-east-1", "cafe.image.aws-profile=", "cafe.image.path-style=true"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
@ResourceLock(Resources.SYSTEM_PROPERTIES)
class AdminImageUploadHttpTests {
    private static final String ROUTE = "/app/admin/images";
    private static final Map<String, Stored> objects = new ConcurrentHashMap<>();
    private static HttpServer s3;
    private static String oldAccessKey, oldSecret;
    private static volatile boolean rejectWrites;

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwords;
    @LocalServerPort int port;
    private MockHttpSession admin;

    @DynamicPropertySource
    static void endpoint(DynamicPropertyRegistry registry) throws IOException {
        s3 = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s3.createContext("/test-images/", exchange -> {
            try (exchange) {
                byte[] bytes = exchange.getRequestBody().readAllBytes();
                if (rejectWrites || !"PUT".equals(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(403, -1);
                    return;
                }
                var headers = exchange.getRequestHeaders();
                objects.put(exchange.getRequestURI().getPath(), new Stored(bytes, headers.getFirst("Content-Type"),
                        headers.getFirst("Cache-Control"), headers.getFirst("Authorization").startsWith("AWS4-HMAC-SHA256 ")));
                exchange.getResponseHeaders().set("ETag", "\"test-etag\"");
                exchange.sendResponseHeaders(200, -1);
            }
        });
        s3.start();
        String origin = "http://127.0.0.1:" + s3.getAddress().getPort();
        registry.add("cafe.image.endpoint", () -> origin);
        registry.add("cafe.image.public-base-url", () -> origin + "/test-images/");
    }

    @BeforeAll
    static void credentials() {
        oldAccessKey = System.setProperty("aws.accessKeyId", "local-test");
        oldSecret = System.setProperty("aws.secretAccessKey", "local-test-secret");
    }

    @AfterAll
    static void close() {
        if (s3 != null) s3.stop(0);
        restore("aws.accessKeyId", oldAccessKey);
        restore("aws.secretAccessKey", oldSecret);
    }

    private static void restore(String name, String value) {
        if (value == null) System.clearProperty(name);
        else System.setProperty(name, value);
    }

    @BeforeEach
    void reset() {
        rejectWrites = false;
        objects.clear();
        admin = session(Role.ADMIN);
    }

    @Test
    void uploadsDecodableFormatsWithSignedPutsAndImmutableUrls() throws Exception {
        byte[] png = bitmap("png");
        byte[] webp = Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4TBUAAAAvAUAAAAfQFgJJW7ztb1D/44iI/gcA");
        for (var entry : Map.of("png", png, "jpeg", bitmap("jpeg"), "webp", webp).entrySet()) {
            String path = uploadPath(entry.getValue());
            String extension = entry.getKey().equals("jpeg") ? "jpg" : entry.getKey();
            assertThat(path).matches("/test-images/catalog/local/test/[0-9a-f-]{36}\\." + extension);
            Stored stored = objects.get(path);
            assertThat(stored.bytes()).containsExactly(entry.getValue());
            assertThat(stored.type()).isEqualTo("image/" + entry.getKey());
            assertThat(stored.cache()).isEqualTo("public, max-age=31536000, immutable");
            assertThat(stored.signed()).isTrue();
        }
        String replacement = uploadPath(png);
        assertThat(objects).hasSize(4).containsKey(replacement);
    }

    @Test
    void rejectsInvalidPartsSizesFormatsAndIncompleteImagesBeforePuttingAnObject() throws Exception {
        var ok = file(bitmap("png"));
        mvc.perform(multipart(ROUTE).session(admin).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart(ROUTE).file(ok).file(ok).session(admin).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart(ROUTE).file(ok).file("other", new byte[]{1}).session(admin).with(csrf()))
                .andExpect(status().isBadRequest());
        upload(file(new byte[0])).andExpect(status().isBadRequest());
        upload(file(new byte[5 * 1024 * 1024 + 1])).andExpect(status().isPayloadTooLarge());
        upload(file(bitmap("gif"))).andExpect(status().isUnsupportedMediaType());
        upload(file(Arrays.copyOf(bitmap("png"), 33))).andExpect(status().isBadRequest());
        byte[] oversizedDimensions = bitmap("png");
        var header = ByteBuffer.wrap(oversizedDimensions);
        header.putInt(16, 4000).putInt(20, 4001);
        var crc = new CRC32();
        crc.update(oversizedDimensions, 12, 17);
        header.putInt(29, (int) crc.getValue());
        upload(file(oversizedDimensions)).andExpect(status().isPayloadTooLarge());
        assertThat(objects).isEmpty();
    }

    @Test
    void requiresAdminSessionAndCsrf() throws Exception {
        var image = file(bitmap("png"));
        mvc.perform(multipart(ROUTE).file(image).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(multipart(ROUTE).file(image).session(admin)).andExpect(status().isForbidden());
        for (Role role : List.of(Role.EMPLOYEE, Role.USER)) {
            mvc.perform(multipart(ROUTE).file(image).session(session(role)).with(csrf())).andExpect(status().isForbidden());
        }
        assertThat(objects).isEmpty();
    }

    @Test
    void servletRejectsMalformedAndOversizedMultipartWithJson() throws Exception {
        String account = UUID.randomUUID().toString();
        users.save(new User(account, passwords.encode("test-login"), "테스트", Role.ADMIN));
        var browser = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        var login = send(browser, "/app/admin/login", "application/json",
                HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("id", account, "password", "test-login"))));
        assertThat(login.statusCode()).isEqualTo(200);
        var broken = send(browser, ROUTE, "multipart/form-data", HttpRequest.BodyPublishers.ofString("missing boundary"));
        assertThat(broken.statusCode()).isEqualTo(400);
        assertThat(json.readTree(broken.body()).at("/error/code").asString()).isEqualTo("BAD_REQUEST");

        var body = HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofString("--image\r\nContent-Disposition: form-data; name=\"file\"; filename=\"test.png\"\r\n\r\n"),
                HttpRequest.BodyPublishers.ofByteArray(new byte[5 * 1024 * 1024 + 1]),
                HttpRequest.BodyPublishers.ofString("\r\n--image--\r\n"));
        var oversized = send(browser, ROUTE, "multipart/form-data; boundary=image", body);
        assertThat(oversized.statusCode()).isEqualTo(413);
        assertThat(json.readTree(oversized.body()).at("/error/code").asString()).isEqualTo("PAYLOAD_TOO_LARGE");
        assertThat(objects).isEmpty();
    }

    private HttpResponse<String> send(HttpClient browser, String route, String type, HttpRequest.BodyPublisher body) throws Exception {
        URI origin = URI.create("http://127.0.0.1:" + port);
        var csrf = HttpRequest.newBuilder(origin.resolve("/app/csrf")).build();
        var token = json.readTree(browser.send(csrf, HttpResponse.BodyHandlers.ofString()).body()).path("data");
        var request = HttpRequest.newBuilder(origin.resolve(route)).POST(body).header("Content-Type", type)
                .header(token.path("headerName").asString(), token.path("token").asString()).build();
        return browser.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void storageFailureReturnsNoUrlAndAllowsAnotherAttempt() throws Exception {
        rejectWrites = true;
        byte[] png = bitmap("png");
        upload(file(png)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("IMAGE_STORAGE_UNAVAILABLE")).andExpect(jsonPath("$.data").isEmpty());
        assertThat(objects).isEmpty();
        rejectWrites = false;
        assertThat(objects.get(uploadPath(png)).bytes()).containsExactly(png);
    }

    private ResultActions upload(MockMultipartFile image) throws Exception {
        return mvc.perform(multipart(ROUTE).file(image).session(admin).with(csrf()));
    }

    private String uploadPath(byte[] bytes) throws Exception {
        var result = upload(file(bytes)).andExpect(status().isCreated()).andReturn();
        String url = json.readTree(result.getResponse().getContentAsByteArray()).at("/data/imageUrl").asString();
        return URI.create(url).getPath();
    }

    private static MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("file", "../ignored.jpg", "image/jpeg", bytes);
    }

    private MockHttpSession session(Role role) {
        var user = users.save(new User(UUID.randomUUID().toString(), "unused", "테스트", role));
        var session = new MockHttpSession();
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return session;
    }

    private static byte[] bitmap(String format) throws IOException {
        var bytes = new ByteArrayOutputStream();
        assertThat(ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, bytes)).isTrue();
        return bytes.toByteArray();
    }

    private record Stored(byte[] bytes, String type, String cache, boolean signed) {}
}
