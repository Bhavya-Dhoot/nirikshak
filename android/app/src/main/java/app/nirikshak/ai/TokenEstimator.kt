package app.nirikshak.ai

object TokenEstimator {
    /** ceil(chars / 4) + 300 * images */
    fun estimate(text: String, images: Int): Int = (text.length + 3) / 4 + 300 * images
}
