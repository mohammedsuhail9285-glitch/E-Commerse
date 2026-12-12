package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExternalImageUrlImporterTest {

    private static final byte[] JPEG_BYTES =
            new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

    private CloudinaryProperties properties;
    private ImageStorageGateway storageGateway;
    private HttpClient httpClient;
    private ExternalImageUrlImporter.DnsResolver dnsResolver;
    private ExternalImageUrlImporter importer;

    @BeforeEach
    void setUp() {
        properties = new CloudinaryProperties(
                "demo",
                "key",
                "secret",
                "shopsphere/products",
                5L * 1024L * 1024L,
                10
        );
        storageGateway = mock(ImageStorageGateway.class);
        httpClient = mock(HttpClient.class);
        dnsResolver = mock(ExternalImageUrlImporter.DnsResolver.class);
        importer = new ExternalImageUrlImporter(
                properties,
                storageGateway,
                httpClient,
                dnsResolver
        );
    }

    @Test
    void downloadsValidHttpsImageAndUploadsCloudinarySecureUrl() throws Exception {
        when(dnsResolver.resolve("images.example.com"))
                .thenReturn(new InetAddress[]{InetAddress.getByName("93.184.216.34")});

        HttpHeaders headers = mock(HttpHeaders.class);
        when(headers.firstValue("content-type")).thenReturn(Optional.of("image/jpeg"));
        when(headers.firstValueAsLong("content-length")).thenReturn(OptionalLong.of(JPEG_BYTES.length));
        HttpResponse<InputStream> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.headers()).thenReturn(headers);
        when(response.body()).thenReturn(new ByteArrayInputStream(JPEG_BYTES));
        when(httpClient.send(
                any(HttpRequest.class),
                eq(HttpResponse.BodyHandlers.ofInputStream())
        )).thenReturn(response);

        StoredImageResult cloudResult = new StoredImageResult(
                "https://res.cloudinary.com/demo/image/upload/imported.jpg",
                "shopsphere/products/product-55/imported",
                "jpg",
                800,
                600,
                (long) JPEG_BYTES.length
        );
        when(storageGateway.uploadProductImage(
                eq(JPEG_BYTES),
                eq("external.jpg"),
                eq("image/jpeg"),
                eq(55L)
        )).thenReturn(cloudResult);

        StoredImageResult result = importer.importUrl(
                "https://images.example.com/external.jpg",
                55L
        );

        assertThat(result.url()).startsWith("https://res.cloudinary.com/");
        verify(storageGateway).uploadProductImage(
                eq(JPEG_BYTES),
                eq("external.jpg"),
                eq("image/jpeg"),
                eq(55L)
        );
    }

    @Test
    void rejectsHttpUrlsBeforeDnsOrDownload() throws Exception {
        assertThatThrownBy(() -> importer.importUrl("http://images.example.com/image.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("HTTPS");

        verify(dnsResolver, never()).resolve(any());
        verify(httpClient, never()).send(any(), any());
        verify(storageGateway, never()).uploadProductImage(any(), any(), any(), any());
    }

    @Test
    void rejectsPrivateLoopbackAndLinkLocalHosts() throws Exception {
        when(dnsResolver.resolve("private.example"))
                .thenReturn(new InetAddress[]{InetAddress.getByName("10.0.0.8")});
        when(dnsResolver.resolve("loopback.example"))
                .thenReturn(new InetAddress[]{InetAddress.getByName("127.0.0.1")});
        when(dnsResolver.resolve("127.0.0.1"))
                .thenReturn(new InetAddress[]{InetAddress.getByName("127.0.0.1")});

        assertThatThrownBy(() -> importer.importUrl("https://private.example/image.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("private or internal");
        assertThatThrownBy(() -> importer.importUrl("https://loopback.example/image.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("private or internal");
        assertThatThrownBy(() -> importer.importUrl("https://127.0.0.1/image.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("private or internal");

        verify(httpClient, never()).send(any(), any());
        verify(storageGateway, never()).uploadProductImage(any(), any(), any(), any());
    }

    @Test
    void rejectsUnsupportedResponseContentType() throws Exception {
        mockDownload("https://images.example.com/image.jpg", "text/html", JPEG_BYTES);

        assertThatThrownBy(() -> importer.importUrl("https://images.example.com/image.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("JPEG, PNG, or WebP");

        verify(storageGateway, never()).uploadProductImage(any(), any(), any(), any());
    }

    @Test
    void rejectsOversizedAndInvalidImageSignature() throws Exception {
        mockDownload("https://images.example.com/large.jpg", "image/jpeg", new byte[6 * 1024 * 1024]);
        assertThatThrownBy(() -> importer.importUrl("https://images.example.com/large.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("maximum allowed size");

        mockDownload("https://images.example.com/fake.jpg", "image/png", new byte[]{1, 2, 3, 4});
        assertThatThrownBy(() -> importer.importUrl("https://images.example.com/fake.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("invalid");

        verify(storageGateway, never()).uploadProductImage(any(), any(), any(), any());
    }

    @Test
    void reportsDownloadTimeoutWithoutUploading() throws Exception {
        when(dnsResolver.resolve("slow.example"))
                .thenReturn(new InetAddress[]{InetAddress.getByName("93.184.216.34")});
        when(httpClient.send(
                any(HttpRequest.class),
                eq(HttpResponse.BodyHandlers.ofInputStream())
        )).thenThrow(new HttpTimeoutException("timed out"));

        assertThatThrownBy(() -> importer.importUrl("https://slow.example/image.jpg", 1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("timed out");

        verify(storageGateway, never()).uploadProductImage(any(), any(), any(), any());
    }

    @Test
    void returnsExistingOwnCloudinarySecureUrlWithoutDownloading() throws Exception {
        String secureUrl =
                "https://res.cloudinary.com/demo/image/upload/v1/shopsphere/products/product-1/front.jpg";

        StoredImageResult result = importer.importUrl(secureUrl, 1L);

        assertThat(result.url()).isEqualTo(secureUrl);
        assertThat(result.storagePublicId()).isNull();
        verify(httpClient, never()).send(any(), any());
        verify(storageGateway, never()).uploadProductImage(any(), any(), any(), any());
    }

    private void mockDownload(String url, String contentType, byte[] bytes) throws Exception {
        java.net.URI uri = java.net.URI.create(url);
        when(dnsResolver.resolve(uri.getHost()))
                .thenReturn(new InetAddress[]{InetAddress.getByName("93.184.216.34")});

        HttpHeaders headers = mock(HttpHeaders.class);
        when(headers.firstValue("content-type")).thenReturn(Optional.of(contentType));
        when(headers.firstValueAsLong("content-length")).thenReturn(OptionalLong.of(bytes.length));
        HttpResponse<InputStream> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.headers()).thenReturn(headers);
        when(response.body()).thenReturn(new ByteArrayInputStream(bytes));
        when(httpClient.send(
                any(HttpRequest.class),
                eq(HttpResponse.BodyHandlers.ofInputStream())
        )).thenReturn(response);
    }
}
