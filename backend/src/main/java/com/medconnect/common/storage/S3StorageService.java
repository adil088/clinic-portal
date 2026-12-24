package com.medconnect.common.storage;

import com.medconnect.common.config.AppProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

/** AWS S3, or any S3-compatible server when app.storage.endpoint is set. */
@Service
public class S3StorageService implements StorageService {
    private final AppProperties.Storage config;
    private final S3Client client;
    private final S3Presigner presigner;

    public S3StorageService(AppProperties props) {
        this.config = props.storage();
        AwsCredentialsProvider credentials = StringUtils.hasText(config.accessKey())
                ? StaticCredentialsProvider.create(AwsBasicCredentials.create(config.accessKey(), config.secretKey()))
                : DefaultCredentialsProvider.builder().build();
        Region region = Region.of(config.region());
        var clientBuilder = S3Client.builder().region(region).credentialsProvider(credentials);
        var presignerBuilder = S3Presigner.builder().region(region).credentialsProvider(credentials);
        if (StringUtils.hasText(config.endpoint())) {
            String publicEndpoint = StringUtils.hasText(config.publicEndpoint())
                    ? config.publicEndpoint() : config.endpoint();
            clientBuilder.endpointOverride(URI.create(config.endpoint())).forcePathStyle(true);
            presignerBuilder.endpointOverride(URI.create(publicEndpoint))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        this.client = clientBuilder.build();
        this.presigner = presignerBuilder.build();
    }

    @PostConstruct
    void createBucketIfConfigured() {
        if (!config.createBucket()) return;
        try {
            client.createBucket(b -> b.bucket(config.bucket()));
        } catch (BucketAlreadyOwnedByYouException ignored) {
            // already set up
        }
    }

    @PreDestroy
    void close() {
        client.close();
        presigner.close();
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        client.putObject(b -> b.bucket(config.bucket()).key(key).contentType(contentType),
                RequestBody.fromBytes(content));
    }

    @Override
    public byte[] get(String key) {
        return client.getObjectAsBytes(b -> b.bucket(config.bucket()).key(key)).asByteArray();
    }

    @Override
    public String presignedUrl(String key, Duration validFor) {
        return presigner.presignGetObject(p -> p.signatureDuration(validFor)
                .getObjectRequest(g -> g.bucket(config.bucket()).key(key))).url().toString();
    }
}
