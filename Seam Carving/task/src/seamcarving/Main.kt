package seamcarving

import com.sksamuel.scrimage.ImmutableImage
import com.sksamuel.scrimage.nio.PngWriter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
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

data class EnergyMatrix(var energyMatrix: MutableList<MutableList<Double>>) {
    operator fun get(x: Int, y: Int): Double = energyMatrix[x][y]
    operator fun get(x: Int): MutableList<Double> = energyMatrix[x]
    operator fun set(x: Int, y: Int, value: Double) {
        energyMatrix[x][y] = value
    }

    operator fun set(x: Int, value: MutableList<Double>) {
        energyMatrix[x] = value
    }
}

data class CumulativeEnergyMatrix(var cumulativeEnergyMatrix: MutableList<MutableList<Double>>) {
    operator fun get(x: Int, y: Int): Double = cumulativeEnergyMatrix[x][y]
    operator fun get(x: Int): MutableList<Double> = cumulativeEnergyMatrix[x]
    operator fun set(x: Int, y: Int, value: Double) {
        cumulativeEnergyMatrix[x][y] = value
    }

    operator fun set(x: Int, value: MutableList<Double>) {
        cumulativeEnergyMatrix[x] = value
    }

    val width: Int get() = cumulativeEnergyMatrix.size
    val height: Int get() = cumulativeEnergyMatrix[0].size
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
 * calculate energy matrix for the given image
 *
 * @param width width of the image
 * @param height height of the image
 * @param image image to calculate energy matrix for
 *
 * @return energy matrix for the given image
 */
suspend fun calculateEnergyMatrix(width: Int, height: Int, image: ImmutableImage): EnergyMatrix = coroutineScope {
    val energyDeferredMatrix = List(width) { i ->
        List(height) { j ->
            async { getEnergy(i, j, width, height, image) }
        }
    }
    val energyMatrix: EnergyMatrix = EnergyMatrix(MutableList(width) { MutableList(height) { 0.0 } })

    for (i in 0 until width) {
        val rowValues = energyDeferredMatrix[i].awaitAll()
        for (j in 0 until height) {
            energyMatrix[i][j] = rowValues[j]
        }
    }
    return@coroutineScope energyMatrix
}

/**
 * calculate the next minimum energy value
 *
 * @param x x coordinate of the pixel
 * @param y y coordinate of the pixel
 * @param energyMatrix energy matrix for the given image
 * @param cumulativeEnergyMatrix cumulative energy matrix for the given image
 *
 * @return next minimum energy value
 */
fun getNextEnergy(x: Int, y: Int, energyMatrix: EnergyMatrix, cumulativeEnergyMatrix: CumulativeEnergyMatrix): Double {
    val xValues = listOf(x - 1, x, x + 1).filter { it >= 0 && it < energyMatrix.energyMatrix.size }
    var energies = mutableListOf<Double>()
    for (i in xValues) {
        energies.add(energyMatrix[x][y] + cumulativeEnergyMatrix[i][y - 1])
    }
    return energies.minOrNull() ?: 0.0
}

/**
 * calculate cumulative energy matrix for the given image
 *
 * @param width width of the image
 * @param height height of the image
 *
 * @return energy matrix for the given image
 */
fun calculateCumulativeEnergyMatrix(energyMatrix: EnergyMatrix, width: Int, height: Int): CumulativeEnergyMatrix {
    val cumulativeEnergyMatrix: CumulativeEnergyMatrix =
        CumulativeEnergyMatrix(MutableList(width) { MutableList(height) { 0.0 } })
    for (i in 0 until width) {
        cumulativeEnergyMatrix[i][0] = energyMatrix[i][0]
    }
    for (j in 1 until height) {
        for (i in 0 until width) {
            cumulativeEnergyMatrix[i][j] = getNextEnergy(i, j, energyMatrix, cumulativeEnergyMatrix)
        }
    }

    return cumulativeEnergyMatrix
}

/**
 * gets the vertical seam in the image by finding the path of minimum cumulative energy
 *
 *
 */
fun getSeam(cumulativeEnergyMatrix: CumulativeEnergyMatrix, seam: Seam): Seam {
    val width = cumulativeEnergyMatrix.width
    val height = cumulativeEnergyMatrix.height
    for (i in height - 2 downTo 0) {
        val x = seam[seam.lastIndex].x
        val xValues = listOf(x - 1, x, x + 1).filter { it >= 0 && it < width }
        var minEnergy = Double.MAX_VALUE
        var minX = x
        for (j in xValues) {
            if (cumulativeEnergyMatrix[j][i] < minEnergy) {
                minEnergy = cumulativeEnergyMatrix[j][i]
                minX = j
            }
        }
        seam.add(Point(minX, i))
    }
    return seam
}

/**
 * rotates the image by 90 degrees counterclockwise
 *
 * @param image the image to rotate
 *
 * @return the rotated image
 */
fun rotateImageCCW(image: ImmutableImage): ImmutableImage {
    val width = image.width
    val height = image.height
    val rotatedImage = ImmutableImage.create(height, width)

    var x = width - 1 // x coordinate of image
    var y = 0         // y coordinate of image
    var v = 0         // x coordinate of rotatedImage
    var w = 0         // y coordinate of rotatedImage
    while (x >= 0 && w < width) {
        while (y < height && v < height) {
            rotatedImage.awt().setRGB(v, w, image.awt().getRGB(x, y))
            y++
            v++
        }
        x--
        y = 0
        v = 0
        w++
    }
    return rotatedImage
}

/**
 * finds a vertical seam in the given image
 *
 * @param image the image to find a vertical seam in
 * @param width the width of the image
 * @param height the height of the image
 *
 * @return the vertical seam in the given image
 */
fun findVerticalSeam(image: ImmutableImage, width: Int, height: Int): Seam {
    val seam: Seam = runBlocking {
        val energyMatrix = calculateEnergyMatrix(width, height, image)
        val cumulativeEnergyMatrix = calculateCumulativeEnergyMatrix(energyMatrix, width, height)

        val bottomRow = (0 until width).map { cumulativeEnergyMatrix[it, height - 1] }
        val minValue = bottomRow.minOrNull() ?: 0.0
        val bottomOfSeam = bottomRow.indexOf(minValue)
        val initialSeam = Seam(mutableListOf(Point(bottomOfSeam, height - 1)))
        getSeam(cumulativeEnergyMatrix, initialSeam)
    }
    return seam
}

/**
 *  rotates the image 90 degrees clockwise
 *
 */
fun rotateImageCW(image: ImmutableImage): ImmutableImage {
    val width = image.width
    val height = image.height
    val rotatedImage = ImmutableImage.create(height, width)

    var x = 0         // x coordinate of image
    var y = 0         // y coordinate of image
    var v = height - 1 // x coordinate of rotatedImage
    var w = 0         // y coordinate of rotatedImage
    while (y < height && v < height) {
        while (x < width && w < width) {
            rotatedImage.awt().setRGB(v, w, image.awt().getRGB(x, y))
            x++
            w++
        }
        x = 0
        y++
        v--
        w = 0
    }
    return rotatedImage
}

/**
 * remove a vertical seam from the image
 *
 * @param image the image to remove the seam from
 * @param seam the seam to remove
 *
 * @return the image with the seam removed
 */
fun removeVerticalSeam(image: ImmutableImage, seam: Seam): ImmutableImage {
    val width = image.width
    val height = image.height
    val newImage = ImmutableImage.create(width - 1, height)

    for (i in 0 until height) {
        var x = seam[i].x
        var y = seam[i].y
        for (j in x until width - 1) {
           image.awt().setRGB(j, y, image.awt().getRGB(j + 1, y))
        }
    }

    for (x in 0 until width - 1) {
        for (y in 0 until height) {
            newImage.awt().setRGB(x, y, image.awt().getRGB(x, y))
            }
        }
    return newImage
}

fun main(vararg args: String) {
    if (args.size == 8) {
        val inputFileName = args[1]
        val outputFileName = args[3]
        val verticalSeamsToRemove = args[5].toInt()
        val horizontalSeamsToRemove = args[7].toInt()
        val inFile = File(inputFileName)
        if (inFile.exists()) {
            var image = ImmutableImage.loader().fromFile(inFile)
            for (i in 0 until verticalSeamsToRemove) {
                val width = image.width
                val height = image.height

                val seam = findVerticalSeam(image, width, height)

                image = removeVerticalSeam(image, seam)
            }

            image = rotateImageCCW(image)
            for (i in 0 until horizontalSeamsToRemove) {
                val width = image.width
                val height = image.height
                val seam = findVerticalSeam(image, width, height)
                image = removeVerticalSeam(image, seam)
            }

            image = rotateImageCW(image)

            image.output(PngWriter.NoCompression, File(outputFileName))
        }

    }
}