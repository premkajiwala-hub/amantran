package com.amantran.app.platform

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.amantran.app.model.Lang
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * AI4Bharat's IndicXlit v1.0 (MIT): spells a word written in English letters in Gujarati or Hindi
 * letters, by how it sounds. The official model, converted at full precision (see
 * tools/indicxlit/README.md), run on the phone with ONNX Runtime; no internet.
 *
 * [candidates] searches the way AI4Bharat's own engine (fairseq) does with its default settings,
 * so it gives the same answers in the same order: beam 4, the end of the word not allowed before
 * its first letter, a finished spelling kept only from the best [BEAM] choices of a step, and
 * each spelling scored by its total log-probability divided by its length (end included).
 * IndicXlitTest checks this against the official engine's output for several hundred names.
 */
class IndicXlit private constructor(encoder: ByteArray, decoder: ByteArray, vocab: List<String>) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val enc: OrtSession
    private val dec: OrtSession
    private val src: Map<String, Long>
    private val tgt: List<String>

    init {
        // No usage reports to Microsoft (see also AndroidManifest.xml).
        runCatching { env.setTelemetry(false) }
        val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        enc = env.createSession(encoder, options)
        dec = env.createSession(decoder, options)
        val rows = vocab.filter { it.isNotEmpty() }.map { it.split('\t', limit = 2) }
        src = rows.filter { it[0] == "s" }.mapIndexed { i, r -> r[1] to i.toLong() }.toMap()
        tgt = rows.filter { it[0] == "t" }.map { it[1] }
    }

    companion object {
        /** Changes when the model or the search changes, so remembered answers are worked out again. */
        const val VERSION = "indicxlit-v1.0-fp32-beam4"
        const val BEAM = 4
        private const val PAD = 1
        private const val EOS = 2
        private const val UNK = 3L
        private const val LAYERS = 6
        private const val HEADS = 4
        private const val HEAD_DIM = 64
        private const val MAX_LEN = 200
        private const val DIR = "indicxlit"

        fun fromAssets(context: Context): IndicXlit = IndicXlit(
            context.assets.open("$DIR/indicxlit-encoder.onnx").use { it.readBytes() },
            context.assets.open("$DIR/indicxlit-decoder.onnx").use { it.readBytes() },
            context.assets.open("$DIR/indicxlit-vocab.txt").bufferedReader().readLines(),
        )

        fun fromFiles(dir: File): IndicXlit = IndicXlit(
            File(dir, "indicxlit-encoder.onnx").readBytes(),
            File(dir, "indicxlit-decoder.onnx").readBytes(),
            File(dir, "indicxlit-vocab.txt").readLines(Charsets.UTF_8),
        )

        /**
         * The top spelling of each of [words] in [lang], with the model opened for this batch and
         * closed after (it takes ~150 MB while open). Words it can't spell are left out.
         */
        fun spellAll(open: () -> IndicXlit, words: List<String>, lang: Lang): Map<String, String> =
            open().use { x -> words.mapNotNull { w -> runCatching { x.spell(w, lang) }.getOrNull()?.let { w to it } }.toMap() }
    }

    private class Hypo(val tokens: List<Int>, val score: Float)

    /**
     * Up to [nbest] spellings of [word] (English letters) in [lang], best first. Letters the model
     * doesn't know count as unknown, as in the official engine.
     */
    fun candidates(word: String, lang: Lang, nbest: Int = BEAM): List<String> {
        require(lang != Lang.EN)
        val ids = buildList {
            add(src.getValue("__${lang.code}__"))
            word.lowercase().forEach { add(src[it.toString()] ?: UNK) }
            add(EOS.toLong())
        }.toLongArray()
        val v = tgt.size
        val srcTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong()))
        val encoded = try {
            enc.run(mapOf("src" to srcTensor))
        } finally {
            srcTensor.close()
        }
        val crossK = encoded.get(0) as OnnxTensor
        val crossV = encoded.get(1) as OnnxTensor
        try {
            var live = listOf(Hypo(emptyList(), 0f))
            val done = mutableListOf<Pair<List<Int>, Double>>()
            var t = 0
            var selfK = FloatArray(0)
            var selfV = FloatArray(0)
            for (step in 0..MAX_LEN) {
                val b = live.size
                val token = LongArray(b) { (live[it].tokens.lastOrNull() ?: EOS).toLong() }
                val shape = longArrayOf(LAYERS.toLong(), b.toLong(), HEADS.toLong(), t.toLong(), HEAD_DIM.toLong())
                val inputs = mapOf(
                    "token" to OnnxTensor.createTensor(env, LongBuffer.wrap(token), longArrayOf(b.toLong(), 1)),
                    "pos" to OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(step.toLong())), longArrayOf(1)),
                    "self_k" to OnnxTensor.createTensor(env, FloatBuffer.wrap(selfK), shape),
                    "self_v" to OnnxTensor.createTensor(env, FloatBuffer.wrap(selfV), shape),
                    "cross_k" to crossK,
                    "cross_v" to crossV,
                )
                val logp: FloatArray
                val newK: FloatArray
                val newV: FloatArray
                dec.run(inputs).use { out ->
                    logp = floats(out.get(0) as OnnxTensor)
                    newK = floats(out.get(1) as OnnxTensor)
                    newV = floats(out.get(2) as OnnxTensor)
                }
                listOf("token", "pos", "self_k", "self_v").forEach { inputs.getValue(it).close() }
                // Each hypothesis's score for every next letter, in float like the official engine.
                val total = FloatArray(b * v)
                for (h in 0 until b) {
                    for (j in 0 until v) {
                        var lp = logp[h * v + j]
                        if (j == PAD) lp = Float.NEGATIVE_INFINITY
                        if (j == EOS && step == 0) lp = Float.NEGATIVE_INFINITY
                        if (step == MAX_LEN && j != EOS) lp = Float.NEGATIVE_INFINITY
                        total[h * v + j] = live[h].score + lp
                    }
                }
                // The best 2 x beam choices; equal scores keep their order.
                val order = total.indices.sortedWith(compareByDescending<Int> { total[it] }).take(2 * BEAM)
                for (k in order.take(BEAM)) {
                    val s = total[k]
                    if (k % v == EOS && s != Float.NEGATIVE_INFINITY && done.size < BEAM) {
                        done += live[k / v].tokens to s.toDouble() / (step + 1)
                    }
                }
                if (done.size >= BEAM) break
                val next = order.filter { it % v != EOS && total[it] != Float.NEGATIVE_INFINITY }.take(BEAM)
                if (next.isEmpty()) break
                live = next.map { Hypo(live[it / v].tokens + (it % v), total[it]) }
                // Keep the attention cache of the hypotheses that go on, in their new order.
                val origin = next.map { it / v }
                t += 1
                selfK = gather(newK, origin, b, t)
                selfV = gather(newV, origin, b, t)
            }
            return done.sortedByDescending { it.second }.take(nbest).map { (tokens, _) -> tokens.joinToString("") { tgt[it] } }
        } finally {
            encoded.close()
        }
    }

    /** The best spelling of [word] in [lang], or null when the model gives none. */
    fun spell(word: String, lang: Lang): String? = candidates(word, lang, 1).firstOrNull()?.takeIf { it.isNotEmpty() }

    private fun floats(t: OnnxTensor): FloatArray {
        val buf = t.floatBuffer
        return FloatArray(buf.remaining()).also { buf.get(it) }
    }

    /** [6, B, 4, T, 64] cache rows for the hypotheses in [origin], in that order. */
    private fun gather(cache: FloatArray, origin: List<Int>, b: Int, t: Int): FloatArray {
        val row = HEADS * t * HEAD_DIM
        val out = FloatArray(LAYERS * origin.size * row)
        for (l in 0 until LAYERS) {
            origin.forEachIndexed { i, from ->
                System.arraycopy(cache, (l * b + from) * row, out, (l * origin.size + i) * row, row)
            }
        }
        return out
    }

    override fun close() {
        enc.close()
        dec.close()
    }
}
