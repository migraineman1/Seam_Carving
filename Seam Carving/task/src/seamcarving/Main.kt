package seamcarving

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

fun main(vararg args: String) {
    if (args.size == 4) {
        val inputFileName = args[1]
        val outputFileName = args[3]
        val inFile = File(inputFileName)
        if (inFile.exists()) {
            val outputFile = File(outputFileName)
            val image = ImageIO.read(inFile)
            val width = image.width
            val height = image.height
            for (i in 0 until width) {
                for (j in 0 until height) {
                    val colorInt: Int = image.getRGB(i, j)

// Method A: Using the Color class
                    val color = Color(colorInt, false)
                    val red = color.red
                    val green = color.green
                    val blue = color.blue

                    image.setRGB(
                        i, j,
                        Color(255 - red, 255 - green, 255 - blue).rgb
                    )
                }
            }
            ImageIO.write(image, "png", outputFile)
        }
    }
}