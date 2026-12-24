package com.medconnect.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medconnect.common.dto.ApiResponse;
import com.medconnect.common.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.IOException;

/** Bodies are read into memory, some before the caller is known, so a few huge ones could stop the server. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class RequestSizeFilter extends OncePerRequestFilter {
    private static final long MAX_BYTES = 2 * 1024 * 1024;   // as spring.servlet.multipart.max-request-size

    private final ObjectMapper mapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long length = request.getContentLengthLong();
        if (length > MAX_BYTES) {
            response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            mapper.writeValue(response.getOutputStream(),
                    ApiResponse.error(ErrorCode.BAD_REQUEST.name(), "Upload is too large"));
            return;
        }
        // a chunked request does not announce its size, so it is counted while it is read
        chain.doFilter(length >= 0 ? request : new HttpServletRequestWrapper(request) {
            private ServletInputStream limited;

            @Override
            public ServletInputStream getInputStream() throws IOException {
                if (limited == null) limited = new LimitedStream(super.getInputStream());
                return limited;
            }
        }, response);
    }

    @RequiredArgsConstructor
    private static class LimitedStream extends ServletInputStream {
        private final ServletInputStream in;
        private long total;

        @Override
        public int read() throws IOException {
            int b = in.read();
            if (b >= 0) count(1);
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int n = in.read(buffer, offset, length);
            if (n > 0) count(n);
            return n;
        }

        private void count(int bytes) {
            total += bytes;
            if (total > MAX_BYTES) throw new MaxUploadSizeExceededException(MAX_BYTES);
        }

        @Override
        public boolean isFinished() {
            return in.isFinished();
        }

        @Override
        public boolean isReady() {
            return in.isReady();
        }

        @Override
        public void setReadListener(ReadListener listener) {
            in.setReadListener(listener);
        }
    }
}
