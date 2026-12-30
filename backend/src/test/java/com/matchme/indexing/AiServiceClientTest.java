package com.matchme.indexing;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AiServiceClientTest {

    @Test
    void embedsTextAndParsesVector() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ai.local");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AiServiceClient client = new AiServiceClient(builder.build(), 3, 3);

        server.expect(requestTo("http://ai.local/embed/text"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.text").value("sunset beach"))
                .andRespond(withSuccess("{\"embedding\":[0.1,0.2,0.3],\"dim\":3}", MediaType.APPLICATION_JSON));

        float[] vector = client.embedText("sunset beach");
        assertThat(vector).containsExactly(0.1f, 0.2f, 0.3f);
        server.verify();
    }

    @Test
    void detectsFacesAndRejectsWrongDimension() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ai.local");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AiServiceClient client = new AiServiceClient(builder.build(), 3, 3);

        server.expect(requestTo("http://ai.local/faces/detect"))
                .andRespond(withSuccess(
                        "{\"faces\":[{\"bbox\":[0.1,0.2,0.3,0.4],\"score\":0.98,\"embedding\":[0.5,0.5,0.7]}]}",
                        MediaType.APPLICATION_JSON
                ));

        List<AiServiceClient.DetectedFace> faces = client.detectFaces(new byte[]{1, 2, 3}, "selfie.jpg");
        assertThat(faces).hasSize(1);
        assertThat(faces.getFirst().score()).isEqualTo(0.98f);
        assertThat(faces.getFirst().embedding()).containsExactly(0.5f, 0.5f, 0.7f);
        server.verify();

        server.reset();
        server.expect(requestTo("http://ai.local/embed/text"))
                .andRespond(withSuccess("{\"embedding\":[0.1,0.2],\"dim\":2}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.embedText("cars"))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("dimension mismatch");
    }
}
