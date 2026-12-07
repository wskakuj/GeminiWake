// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.KeywordSpotter;
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig;
import com.k2fsa.sherpa.onnx.OnlineModelConfig;
import com.k2fsa.sherpa.onnx.OnlineStream;
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig;

/** Single-worker streaming keyword detection; PCM never persisted. */
final class WakeEngine implements AutoCloseable {
    private static final String DIR = "kws/";
    private KeywordSpotter spotter;
    private OnlineStream stream;

    static String label(int phrase) { return phrase == 1 ? "Hey Gemini" : "Hey Google"; }

    static String keyword(int phrase) {
        return phrase == 1
            ? "HH EY1 JH EH1 M AH0 N AY2 @Hey_Gemini"
            : "HH EY1 G UW1 G AH0 L @Hey_Google/HH EY1 G UW1 G L @Hey_Google_reduced/HH EY1 G UW1 G IH0 L @Hey_Google_variant";
    }

    void open(AssetManager assets, int phrase, float threshold, float score) {
        OnlineTransducerModelConfig transducer = new OnlineTransducerModelConfig();
        transducer.setEncoder(DIR + "encoder-epoch-13-avg-2-chunk-16-left-64.int8.onnx");
        transducer.setDecoder(DIR + "decoder-epoch-13-avg-2-chunk-16-left-64.onnx");
        transducer.setJoiner(DIR + "joiner-epoch-13-avg-2-chunk-16-left-64.int8.onnx");
        OnlineModelConfig model = new OnlineModelConfig();
        model.setTransducer(transducer);
        model.setTokens(DIR + "tokens.txt");
        model.setNumThreads(1);
        model.setProvider("cpu");
        model.setModelType("zipformer2");
        model.setDebug(false);
        FeatureConfig feat = new FeatureConfig();
        feat.setSampleRate(16000);
        feat.setFeatureDim(80);
        KeywordSpotterConfig config = new KeywordSpotterConfig();
        config.setFeatConfig(feat);
        config.setModelConfig(model);
        config.setMaxActivePaths(8);
        config.setKeywordsFile(DIR + "empty_keywords.txt");
        config.setKeywordsScore(score);
        config.setKeywordsThreshold(threshold);
        config.setNumTrailingBlanks(1);
        spotter = new KeywordSpotter(assets, config);
    }

    void newStream(int phrase) {
        releaseStream();
        stream = spotter.createStream(keyword(phrase));
        if (stream == null || stream.getPtr() == 0) {
            stream = null;
            throw new IllegalStateException("Keyword stream rejected");
        }
    }

    String accept(float[] frame) {
        stream.acceptWaveform(frame, 16000);
        while (spotter.isReady(stream)) {
            spotter.decode(stream);
            String detected = spotter.getResult(stream).getKeyword();
            if (detected != null && !detected.isEmpty()) {
                spotter.reset(stream);
                return detected;
            }
        }
        return null;
    }

    void releaseStream() {
        OnlineStream old = stream;
        stream = null;
        if (old != null) old.release();
    }

    @Override public void close() {
        try {
            releaseStream();
        } finally {
            KeywordSpotter old = spotter;
            spotter = null;
            if (old != null) old.release();
        }
    }
}
