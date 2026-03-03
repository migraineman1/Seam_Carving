package seamcarving

import com.sksamuel.scrimage.ImmutableImage
import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.update
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking

/**
 * Calculates the squared difference in color values between two adjacent pixels horizontally.
 *
 *  @param _x - The x-coordinate of the pixel in the image.
 *  @param y - The y-coordinate of the pixel in the image.
 *  @param width - The width of the image.
 *  @param image - The image to calculate the difference in color values for.
 *  @return The squared difference in color values between the two adjacent pixels.
 */
fun deltaXSquared(_x: Int, y: Int, width: Int, image: ImmutableImage): Int {
    var x = _x
    if (x == 0) x = 1
    if (x == width - 1) x = width - 2

    //var colorInt: Int = image.getRGB(x - 1, y)
    var pixel = image.pixel(x - 1, y)
    val red1 = pixel.red()
    val green1 = pixel.green()
    val blue1 = pixel.blue()

    pixel = image.pixel(x + 1, y)
    val red2 = pixel.red()
    val green2 = pixel.green()
    val blue2 = pixel.blue()

    return (red1 - red2) * (red1 - red2) + (green1 - green2) * (green1 - green2) + (blue1 - blue2) * (blue1 - blue2)
}

/**
 * Calculates the squared difference in color values between two adjacent pixels vertically.
 *
 *  @param x - The x-coordinate of the pixel in the image.
 *  @param _y - The y-coordinate of the pixel in the image.
 *  @param height - The height of the image.
 *  @param image - The image to calculate the difference in color values for.
 *  @return The squared difference in color values between the two adjacent pixels.
 */

fun deltaYSquared(x: Int, _y: Int, height: Int, image: ImmutableImage): Int {
    var y = _y
    if (y == 0) y = 1
    if (y == height - 1) y = height - 2

    var pixel = image.pixel(x, y - 1)
    val red1 = pixel.red()
    val green1 = pixel.green()
    val blue1 = pixel.blue()

    pixel = image.pixel(x, y + 1)
    val red2 = pixel.red()
    val green2 = pixel.green()
    val blue2 = pixel.blue()

    return (red1 - red2) * (red1 - red2) + (green1 - green2) * (green1 - green2) + (blue1 - blue2) * (blue1 - blue2)
}

/**
 * Calculates the energy of a pixel in the image.
 *
 * @param x - The x-coordinate of the pixel in the image.
 * @param y - The y-coordinate of the pixel in the image.
 * @param width - The width of the image.
 * @param height - The height of the image.
 * @param image - The image to calculate the energy for.
 * @return The energy of the pixel.
 */
fun getEnergy(x: Int, y: Int, width: Int, height: Int, image: ImmutableImage): Double {
    return sqrt(deltaXSquared(x, y, width, image) + deltaYSquared(x, y, height, image).toDouble())
}

/**
 * Calculates the intensity of a pixel based on its energy and maximum energy in the image.
 *
 * @param energy - The energy of the pixel.
 * @param maxEnergy - The maximum energy in the image.
 * @return The intensity of the pixel.
 */
fun calculateIntensity(energy: Double, maxEnergy: Double): Int {
    return (255 * energy / maxEnergy).toInt()
}

fun main(vararg args: String) {
    if (args.size == 4) {
        val inputFileName = args[1]
        val outputFileName = args[3]
        val inFile = File(inputFileName)
        if (inFile.exists()) {
            val outputFile = File(outputFileName)
            
            val image = ImmutableImage.loader().fromFile(inFile)
            val width = image.width
            val height = image.height
            val energyMatrix = MutableList(width) { MutableList(height) { 0.0 } }

            runBlocking {
                val maxEnergyValue = atomic(0.0)
                fun maxEnergyUpdate(energy: Double) {
                    maxEnergyValue.update { if (energy > it) energy else it }
                }

                val energyDeferredMatrix = MutableList(width) { i ->
                    MutableList(height) { j ->
                        async { getEnergy(i, j, width, height, image!!) }
                    }
                }

                for (i in 0 until width) {
                    val rowValues = energyDeferredMatrix[i].awaitAll()
                    for (j in 0 until height) {
                        energyMatrix[i][j] = rowValues[j]
                        maxEnergyUpdate(energyMatrix[i][j])
                    }
                }

                val outputImage = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
                for (i in 0 until width) {
                    for (j in 0 until height) {
                        val intensity = calculateIntensity(energyMatrix[i][j], maxEnergyValue.value)
                        outputImage.setRGB(i, j, Color(intensity, intensity, intensity).rgb)
                    }
                }
                ImageIO.write(outputImage, "png", outputFile)
            }

        }
    }
}