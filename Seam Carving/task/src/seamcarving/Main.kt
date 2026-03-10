package seamcarving

import com.sksamuel.scrimage.ImmutableImage
import com.sksamuel.scrimage.nio.PngWriter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.Color.RED
import java.io.File
import kotlin.math.sqrt

data class Point(val x: Int, val y: Int)
data class Seam(val seam: MutableList<Point>) {
    val size: Int get() = seam.size
    val lastIndex: Int get() = seam.lastIndex
    fun add(point: Point) = seam.add(point)
    operator fun get(index: Int): Point = seam[index]
    operator fun iterator() = seam.iterator()
}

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


fun main(vararg args: String) {
    if (args.size == 4) {
        val inputFileName = args[1]
        val outputFileName = args[3]
        val inFile = File(inputFileName)
        if (inFile.exists()) {
            var image = ImmutableImage.loader().fromFile(inFile)
            val width = image.width
            val height = image.height
            val energyMatrix = MutableList(width) { MutableList(height) { 0.0 } }
            var seam = Seam(mutableListOf())

            runBlocking {
                val energyDeferredMatrix = MutableList(width) { i ->
                    MutableList(height) { j ->
                        async { getEnergy(i, j, width, height, image) }
                    }
                }

                for (i in 0 until width) {
                    val rowValues = energyDeferredMatrix[i].awaitAll()
                    for (j in 0 until height) {
                        energyMatrix[i][j] = rowValues[j]
                    }
                }

                // swap height and width, x and y to spin it sideways

                val cumulativeEnergyMatrix = MutableList(height) { MutableList(width) { 0.0 } }
                for (x in 0 until height) cumulativeEnergyMatrix[x][0] = (energyMatrix[0][x])

                for (y in 1 until width) {
                    for (x in 0 until height) {
                        // Find the minimum distTo of the 3 pixels above
                        val prevMin = listOf(x - 1, x, x + 1)
                            .filter { it in 0 until height }
                            .map { cumulativeEnergyMatrix[it][y - 1] }
                            .minOrNull() ?: 0.0

                        cumulativeEnergyMatrix[x][y] = energyMatrix[y][x] + prevMin
                    }
                }

                var minX = 0
                var minEnergy = Double.MAX_VALUE
                for (x in 0 until height) {
                    if (cumulativeEnergyMatrix[x][width - 1] < minEnergy) {
                        minEnergy = cumulativeEnergyMatrix[x][width - 1]
                        minX = x
                    }
                }

                var currentX = minX
                seam.add(Point(currentX, width - 1))
                for (y in width - 2 downTo 0) {
                    val nextX = listOf(currentX - 1, currentX, currentX + 1)
                        .filter { it in 0 until height }
                        .minByOrNull { cumulativeEnergyMatrix[it][y] } ?: currentX
                    currentX = nextX
                    seam.add(Point(currentX, y))
                }
            }
            val seamPoints = seam.seam.toSet()
            image = image.map {
                if (seamPoints.contains(Point(it.y, it.x))) RED else Color(it.red(), it.green(), it.blue(), it.alpha())
            }

            image.output(PngWriter.NoCompression, File(outputFileName))
        }

    }
}