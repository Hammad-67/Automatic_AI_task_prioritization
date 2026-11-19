package com.waypoint.knowledge;

public class DeterministicHashEmbeddingService implements EmbeddingService {
    @Override
    public float[] embed(String text) {
        if (text == null || text.isBlank()) {
            return new float[32];
        }
        float[] vector = new float[32];
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int index = (i % 32);
            vector[index] += (float) ch / 255.0f;
        }
        return vector;
    }
}
