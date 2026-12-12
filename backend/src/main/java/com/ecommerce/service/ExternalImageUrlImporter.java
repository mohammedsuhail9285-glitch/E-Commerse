package com.ecommerce.service;

import com.ecommerce.config.CloudinaryProperties;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.service.ImageStorageGateway.StoredImageResult;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Downloads external product images only after HTTPS and SSRF validation, verifies the image
 * binary and MIME type, then uploads the bytes through the configured cloud storage gateway.
 */
@Service
public class ExternalImageUrlImporter {

    private static final Logger log = LoggerFactory.getLogger(ExternalImageUrlImporter.class);
    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_REDIRECTS = 3;

    private final CloudinaryProperties properties;
    private final ImageStorageGateway imageStorageGateway;
    private final HttpClient httpClient;
    private final DnsResolver dnsResolver;

    @Autowired
    public ExternalImageUrlImporter(
            CloudinaryProperties properties,
            ImageStorageGateway imageStorageGateway
    ) {
        this(
                properties,
                imageStorageGateway,
                HttpClient.newBuilder()
                        .connectTimeout(DOWNLOAD_TIMEOUT)
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build(),
                host -> InetAddress.getAllByName(host)
        );
    }

    ExternalImageUrlImporter(
            CloudinaryProperties properties,
            ImageStorageGateway imageStorageGateway,
            HttpClient httpClient,
            DnsResolver dnsResolver
    ) {
        this.properties = properties;
        this.imageStorageGateway = imageStorageGateway;
        this.httpClient = httpClient;
        this.dnsResolver = dnsResolver;
    }

    public StoredImageResult importUrl(String rawUrl, Long productId) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }

        String trimmed = rawUrl.trim();
        URI uri = parseHttpsUri(trimmed);
        if (isOwnCloudinaryUrl(uri)) {
            return new StoredImageResult(trimmed, null, null, null, null, null);
        }

        validateDestination(uri);

        DownloadedImage downloaded;
        try {
            downloaded = download(uri);
        } catch (HttpTimeoutException ex) {
            throw new BadRequestException("External image download timed out.");
        } catch (IOException ex) {
            throw new BadRequestException("Unable to download the external image.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BadRequestException("External image download was interrupted.");
        }

        if (downloaded.bytes().length == 0) {
            throw new BadRequestException("External image must not be empty.");
        }
        if (downloaded.bytes().length > properties.getMaxFileSizeBytes()) {
            throw new BadRequestException(
                    "External image exceeds the maximum allowed size of "
                            + formatSizeLimit(properties.getMaxFileSizeBytes()) + "."
            );
        }

        String declaredMime = normalizeContentType(downloaded.contentType());
        if (declaredMime == null || !ALLOWED_IMAGE_TYPES.contains(declaredMime)) {
            throw new BadRequestException(
                    "External image must return JPEG, PNG, or WebP content."
            );
        }

        String detectedMime = ImageFileValidator.detectSignatureMime(downloaded.bytes());
        if (detectedMime == null || !detectedMime.equals(declaredMime)) {
            throw new BadRequestException(
                    "External image content is invalid or does not match its declared image type."
            );
        }

        String filename = filenameFromUri(uri, detectedMime);
        return imageStorageGateway.uploadProductImage(
                downloaded.bytes(),
                filename,
                detectedMime,
                productId
        );
    }

    private URI parseHttpsUri(String rawUrl) {
        URI uri;
        try {
            uri = new URI(rawUrl);
        } catch (URISyntaxException ex) {
            throw new BadRequestException("Image URL is malformed.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new BadRequestException("Image URL must use HTTPS.");
        }
        if (uri.getRawUserInfo() != null
                || uri.getHost() == null
                || uri.getHost().isBlank()) {
            throw new BadRequestException("Image URL must be a valid public HTTPS URL.");
        }
        return uri;
    }

    private boolean isOwnCloudinaryUrl(URI uri) {
        if (!"res.cloudinary.com".equalsIgnoreCase(uri.getHost())) {
            return false;
        }
        String path = uri.getPath();
        return path != null
                && path.length() > 1
                && path.contains("/image/upload/");
    }

    private void validateDestination(URI uri) {
        String host = uri.getHost();
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (normalizedHost.equals("localhost")
                || normalizedHost.endsWith(".localhost")
                || normalizedHost.endsWith(".local")
                || normalizedHost.endsWith(".internal")
                || normalizedHost.endsWith(".home")
                || normalizedHost.endsWith(".lan")) {
            throw new BadRequestException("External image host is not allowed.");
        }

        try {
            InetAddress[] addresses = dnsResolver.resolve(normalizedHost);
            if (addresses == null || addresses.length == 0) {
                throw new BadRequestException("External image host could not be resolved.");
            }
            for (InetAddress address : addresses) {
                if (isBlockedAddress(address)) {
                    throw new BadRequestException("External image host is private or internal.");
                }
            }
        } catch (UnknownHostException ex) {
            throw new BadRequestException("External image host could not be resolved.");
        }
    }

    private DownloadedImage download(URI uri) throws IOException, InterruptedException {
        URI current = uri;
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            validateDestination(current);

            HttpRequest request = HttpRequest.newBuilder(current)
                    .timeout(DOWNLOAD_TIMEOUT)
                    .header("Accept", "image/jpeg,image/png,image/webp")
                    .GET()
                    .build();
            HttpResponse<InputStream> response;
            try {
                response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            } catch (java.net.http.HttpTimeoutException ex) {
                throw ex;
            }

            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                String location = response.headers().firstValue("location").orElse(null);
                if (location == null || redirectCount == MAX_REDIRECTS) {
                    throw new IOException("External image redirected too many times or without a location.");
                }
                URI next = current.resolve(location);
                current = parseHttpsUri(next.toString());
                continue;
            }
            if (status < 200 || status >= 300) {
                throw new IOException("External image download returned HTTP " + status + ".");
            }

            response.headers().firstValueAsLong("content-length").ifPresent(length -> {
                if (length > properties.getMaxFileSizeBytes()) {
                    throw new BadRequestException(
                            "External image exceeds the maximum allowed size of "
                                    + formatSizeLimit(properties.getMaxFileSizeBytes()) + "."
                    );
                }
            });

            String contentType = response.headers().firstValue("content-type").orElse(null);
            try (InputStream input = response.body()) {
                byte[] bytes = readBounded(input, properties.getMaxFileSizeBytes());
                return new DownloadedImage(bytes, contentType);
            }
        }
        throw new IOException("External image redirected too many times.");
    }

    private static byte[] readBounded(InputStream input, long maxBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new BadRequestException(
                        "External image exceeds the maximum allowed size of "
                                + formatSizeLimit(maxBytes) + "."
                );
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        return contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
    }

    private static String filenameFromUri(URI uri, String detectedMime) {
        String path = uri.getPath();
        if (path != null) {
            int slash = path.lastIndexOf('/');
            String name = slash >= 0 ? path.substring(slash + 1) : path;
            if (!name.isBlank()) {
                return name.length() > 200 ? name.substring(0, 200) : name;
            }
        }
        return "external-product-image" + switch (detectedMime) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            default -> ".webp";
        };
    }

    static boolean isBlockedAddress(InetAddress address) {
        if (address == null
                || address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }

        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address || (address instanceof Inet6Address && isIpv4Mapped(bytes))) {
            byte[] ipv4 = address instanceof Inet4Address
                    ? bytes
                    : new byte[]{bytes[12], bytes[13], bytes[14], bytes[15]};
            int first = Byte.toUnsignedInt(ipv4[0]);
            int second = Byte.toUnsignedInt(ipv4[1]);
            int third = Byte.toUnsignedInt(ipv4[2]);
            if (first == 0
                    || first == 10
                    || (first == 100 && second >= 64 && second <= 127)
                    || (first == 127)
                    || (first == 169 && second == 254)
                    || (first == 172 && second >= 16 && second <= 31)
                    || (first == 192 && (second == 0 || second == 168))
                    || (first == 198 && (second == 18 || second == 19))
                    || (first == 198 && second == 51 && third == 100)
                    || (first == 203 && second == 0 && third == 113)
                    || (first >= 224)
                    || (first == 255)) {
                return true;
            }
        }

        if (address instanceof Inet6Address) {
            byte[] ipv6 = bytes;
            int first = Byte.toUnsignedInt(ipv6[0]);
            int second = Byte.toUnsignedInt(ipv6[1]);
            if (isIpv4Mapped(ipv6)
                    || (first == 0 && isUnspecifiedOrUnicastReserved(ipv6))
                    || ((first & 0xFE) == 0xFC)
                    || (first == 0xFE && (second & 0xC0) == 0x80)
                    || (first == 0xFF)
                    || (first == 0x20 && second == 0x01 && ipv6[2] == 0x0D && ipv6[3] == 0xB8)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isIpv4Mapped(byte[] bytes) {
        if (bytes == null || bytes.length != 16) {
            return false;
        }
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return bytes[10] == (byte) 0xFF && bytes[11] == (byte) 0xFF;
    }

    private static boolean isUnspecifiedOrUnicastReserved(byte[] ipv6) {
        for (byte value : ipv6) {
            if (value != 0) {
                return false;
            }
        }
        return true;
    }

    private static String formatSizeLimit(long maxBytes) {
        if (maxBytes % (1024L * 1024L) == 0) {
            return (maxBytes / (1024L * 1024L)) + " MB";
        }
        return maxBytes + " bytes";
    }

    interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private record DownloadedImage(byte[] bytes, String contentType) {
    }
}
