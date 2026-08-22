package com.sec.android.mimage.photoretouching

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast

import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

import androidx.compose.runtime.*

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.exifinterface.media.ExifInterface

import com.sec.android.mimage.photoretouching.jni.Engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import kotlin.math.roundToInt


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                CartoonEditorScreen()
            }
        }
    }
}


private const val MAX_DECODE_PIXELS = 8_000_000L
private const val MAX_DECODE_DIMENSION = 4096
private const val MAX_SOURCE_PIXELS = 250_000_000L


@Composable
fun CartoonEditorScreen() {

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var originalBitmap by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var cartoonBitmap by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var cartoonStrength by remember {
        mutableFloatStateOf(100f)
    }

    var status by remember {
        mutableStateOf("사진을 선택해 주세요.")
    }

    var isProcessing by remember {
        mutableStateOf(false)
    }

    var isSaving by remember {
        mutableStateOf(false)
    }


    /*
     * =====================================================
     * 사진 선택
     * =====================================================
     */
    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->

            if (uri == null) {
                return@rememberLauncherForActivityResult
            }

            coroutineScope.launch {

                isProcessing = true
                status = "만화 효과 적용 중..."

                // 새 사진 처리 전에 이전 상태의 강한 참조를 제거합니다.
                // 대형 사진을 연속 선택할 때 메모리가 겹쳐 쌓이는 것을 줄입니다.
                originalBitmap = null
                cartoonBitmap = null

                try {

                    val result =
                        withContext(Dispatchers.Default) {

                            val original =
                                loadBitmapWithCorrectOrientation(
                                    context,
                                    uri
                                )

                            val width = original.width
                            val height = original.height
                            val pixelCount = safePixelCount(width, height)

                            val inputPixels =
                                IntArray(pixelCount)

                            val outputPixels =
                                IntArray(pixelCount)

                            original.getPixels(
                                inputPixels,
                                0,
                                width,
                                0,
                                0,
                                width,
                                height
                            )

                            Engine.applyCartoonizePartialSafe(
                                inputPixels,
                                outputPixels,
                                width,
                                height,
                                Rect(
                                    0,
                                    0,
                                    width - 1,
                                    height - 1
                                )
                            )

                            val cartoon =
                                Bitmap.createBitmap(
                                    outputPixels,
                                    width,
                                    height,
                                    Bitmap.Config.ARGB_8888
                                )

                            Pair(
                                original,
                                cartoon
                            )
                        }

                    originalBitmap = result.first
                    cartoonBitmap = result.second

                    cartoonStrength = 100f
                    status = ""

                } catch (e: CancellationException) {

                    throw e

                } catch (e: OutOfMemoryError) {

                    status =
                        "이미지가 너무 커서 처리할 수 없습니다. 다른 사진을 선택해 주세요."

                } catch (e: Exception) {

                    status =
                        e.message ?: "이미지를 처리할 수 없습니다."

                } finally {

                    isProcessing = false
                }
            }
        }


    /*
     * =====================================================
     * 반응형 전체 화면
     * =====================================================
     */
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(
                ComposeColor.White
            )
    ) {

        val compact =
            maxHeight < 650.dp ||
                    maxWidth < 350.dp

        val tablet =
            maxWidth >= 600.dp

        val topBarHeight =
            if (compact) {
                44.dp
            } else {
                48.dp
            }

        val topTextSize =
            if (compact) {
                13.sp
            } else {
                14.sp
            }

        val controlTextSize =
            if (compact) {
                14.sp
            } else {
                15.sp
            }

        val sidePadding =
            when {
                compact -> 6.dp
                tablet -> 20.dp
                else -> 10.dp
            }


        Column(
            modifier =
                Modifier.fillMaxSize()
        ) {


            /*
             * =====================================================
             * 상단바
             * =====================================================
             */
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topBarHeight)
                    .padding(
                        horizontal = sidePadding
                    ),

                verticalAlignment =
                    Alignment.CenterVertically,

                horizontalArrangement =
                    Arrangement.SpaceBetween
            ) {


                TextButton(
                    onClick = {

                        if (!isProcessing) {
                            launcher.launch(
                                "image/*"
                            )
                        }
                    },

                    contentPadding =
                        PaddingValues(
                            horizontal = 8.dp,
                            vertical = 0.dp
                        )
                ) {

                    Text(
                        text =
                            if (isProcessing) {
                                "처리 중"
                            } else {
                                "사진 선택"
                            },

                        fontSize =
                            topTextSize,

                        fontWeight =
                            FontWeight.Normal
                    )
                }


                TextButton(
                    enabled =
                        originalBitmap != null &&
                                cartoonBitmap != null &&
                                !isSaving &&
                                !isProcessing,

                    onClick = {

                        val original =
                            originalBitmap
                                ?: return@TextButton

                        val cartoon =
                            cartoonBitmap
                                ?: return@TextButton


                        coroutineScope.launch {

                            isSaving = true
                            var finalBitmap: Bitmap? = null

                            try {

                                finalBitmap =
                                    withContext(
                                        Dispatchers.Default
                                    ) {

                                        blendCartoonStrength(
                                            original = original,
                                            cartoon = cartoon,
                                            strength =
                                                cartoonStrength
                                                    .roundToInt()
                                        )
                                    }


                                val bitmapToSave =
                                    finalBitmap
                                        ?: throw IllegalStateException(
                                            "저장할 이미지를 만들 수 없습니다."
                                        )

                                withContext(
                                    Dispatchers.IO
                                ) {

                                    saveBitmapToGallery(
                                        context,
                                        bitmapToSave
                                    )
                                }


                                Toast.makeText(
                                    context,
                                    "이미지가 저장되었습니다.",
                                    Toast.LENGTH_SHORT
                                ).show()

                            } catch (e: CancellationException) {

                                throw e

                            } catch (e: OutOfMemoryError) {

                                Toast.makeText(
                                    context,
                                    "메모리가 부족하여 저장하지 못했습니다.",
                                    Toast.LENGTH_LONG
                                ).show()

                            } catch (e: Exception) {

                                Toast.makeText(
                                    context,
                                    e.message ?: "이미지 저장에 실패했습니다.",
                                    Toast.LENGTH_LONG
                                ).show()

                            } finally {

                                finalBitmap?.recycle()
                                isSaving = false
                            }
                        }
                    },

                    contentPadding =
                        PaddingValues(
                            horizontal = 8.dp,
                            vertical = 0.dp
                        )
                ) {

                    Text(
                        text =
                            if (isSaving) {
                                "저장 중"
                            } else {
                                "저장"
                            },

                        fontSize =
                            topTextSize,

                        fontWeight =
                            FontWeight.Normal
                    )
                }
            }


            HorizontalDivider(
                thickness = 0.5.dp,
                color =
                    ComposeColor(
                        0xFFE6E6E6
                    )
            )


            /*
             * =====================================================
             * 사진 없는 상태
             * =====================================================
             */
            if (
                originalBitmap == null ||
                cartoonBitmap == null
            ) {

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),

                    contentAlignment =
                        Alignment.Center
                ) {

                    Text(
                        text = status,
                        fontSize = 14.sp,
                        color =
                            ComposeColor(
                                0xFF777777
                            )
                    )
                }

            } else {


                /*
                 * =====================================================
                 *
                 * 사진 + 하단 컨트롤 영역
                 *
                 * 사진은 이전 버전처럼 중앙 Fit
                 *
                 * =====================================================
                 */
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {


                    /*
                     * =====================================================
                     * 사진 영역
                     *
                     * 이전 버전과 동일한 느낌:
                     * ContentScale.Fit
                     * =====================================================
                     */
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),

                        contentAlignment =
                            Alignment.Center
                    ) {


                        Image(
                            bitmap =
                                originalBitmap!!
                                    .asImageBitmap(),

                            contentDescription =
                                "원본 이미지",

                            modifier =
                                Modifier.fillMaxSize(),

                            contentScale =
                                ContentScale.Fit
                        )


                        Image(
                            bitmap =
                                cartoonBitmap!!
                                    .asImageBitmap(),

                            contentDescription =
                                "만화 효과",

                            modifier =
                                Modifier.fillMaxSize(),

                            contentScale =
                                ContentScale.Fit,

                            alpha =
                                cartoonStrength /
                                        100f
                        )
                    }


                    /*
                     * =====================================================
                     * 중요
                     *
                     * 별도의 큰 여백 없이
                     * 바로 하단 컨트롤 시작
                     * =====================================================
                     */
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = 4.dp,
                                bottom =
                                    if (compact) {
                                        8.dp
                                    } else {
                                        10.dp
                                    }
                            ),

                        horizontalAlignment =
                            Alignment.CenterHorizontally
                    ) {


                        Text(
                            text =
                                "만화 ${
                                    cartoonStrength
                                        .roundToInt()
                                }",

                            fontSize =
                                controlTextSize,

                            fontWeight =
                                FontWeight.Normal,

                            color =
                                ComposeColor(
                                    0xFF202020
                                )
                        )


                        Spacer(
                            modifier =
                                Modifier.height(
                                    4.dp
                                )
                        )


                        S7CartoonSlider(
                            value =
                                cartoonStrength,

                            onValueChange = { value ->

                                cartoonStrength =
                                    value
                                        .roundToInt()
                                        .coerceIn(
                                            0,
                                            100
                                        )
                                        .toFloat()
                            },

                            modifier =
                                Modifier
                                    .fillMaxWidth(
                                        if (compact) {
                                            0.78f
                                        } else {
                                            0.72f
                                        }
                                    )
                                    .widthIn(
                                        max = 320.dp
                                    )
                        )
                    }
                }
            }
        }
    }
}


/*
 * =========================================================
 * S7 스타일 검정 슬라이더
 * =========================================================
 */
@Composable
fun S7CartoonSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {

    val normalized =
        value
            .coerceIn(
                0f,
                100f
            ) /
                100f


    Canvas(
        modifier = modifier
            .height(
                30.dp
            )
            .pointerInput(Unit) {

                detectTapGestures { offset ->

                    val newValue =
                        (
                                offset.x /
                                        size.width
                                )
                            .coerceIn(
                                0f,
                                1f
                            ) *
                                100f

                    onValueChange(
                        newValue
                    )
                }
            }
            .pointerInput(Unit) {

                detectDragGestures {
                        change,
                        _ ->

                    val newValue =
                        (
                                change.position.x /
                                        size.width
                                )
                            .coerceIn(
                                0f,
                                1f
                            ) *
                                100f

                    onValueChange(
                        newValue
                    )

                    change.consume()
                }
            }
    ) {

        val centerY =
            size.height /
                    2f

        val trackStart =
            7.dp.toPx()

        val trackEnd =
            size.width -
                    7.dp.toPx()

        val usableWidth =
            trackEnd -
                    trackStart

        val thumbX =
            trackStart +
                    usableWidth *
                    normalized


        drawLine(
            color =
                ComposeColor(
                    0xFFD0D0D0
                ),

            start =
                Offset(
                    trackStart,
                    centerY
                ),

            end =
                Offset(
                    trackEnd,
                    centerY
                ),

            strokeWidth =
                2.dp.toPx(),

            cap =
                StrokeCap.Round
        )


        drawLine(
            color =
                ComposeColor.Black,

            start =
                Offset(
                    trackStart,
                    centerY
                ),

            end =
                Offset(
                    thumbX,
                    centerY
                ),

            strokeWidth =
                2.dp.toPx(),

            cap =
                StrokeCap.Round
        )


        drawCircle(
            color =
                ComposeColor.Black,

            radius =
                6.dp.toPx(),

            center =
                Offset(
                    thumbX,
                    centerY
                )
        )
    }
}


/*
 * =========================================================
 * EXIF 방향 보정
 * =========================================================
 */
fun loadBitmapWithCorrectOrientation(
    context: Context,
    uri: Uri
): Bitmap {

    val resolver = context.contentResolver

    val mimeType = resolver.getType(uri)
    if (mimeType != null && !mimeType.startsWith("image/", ignoreCase = true)) {
        throw IllegalArgumentException(
            "이미지 파일만 선택할 수 있습니다."
        )
    }


    val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }

    val boundsStream =
        resolver.openInputStream(uri)
            ?: throw IllegalStateException(
                "사진을 읽을 수 없습니다."
            )

    boundsStream.use { stream ->
        BitmapFactory.decodeStream(
            stream,
            null,
            bounds
        )
    }


    val sourceWidth = bounds.outWidth
    val sourceHeight = bounds.outHeight

    if (sourceWidth <= 0 || sourceHeight <= 0) {
        throw IllegalArgumentException(
            "올바른 이미지 파일이 아닙니다."
        )
    }


    val sourcePixels =
        sourceWidth.toLong() *
                sourceHeight.toLong()

    if (sourcePixels <= 0L || sourcePixels > MAX_SOURCE_PIXELS) {
        throw IllegalArgumentException(
            "이미지 해상도가 너무 큽니다."
        )
    }


    val sampleSize =
        calculateSafeSampleSize(
            sourceWidth,
            sourceHeight
        )


    val decodeOptions =
        BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }


    val decoded =
        resolver
            .openInputStream(uri)
            ?.use { stream ->

                BitmapFactory.decodeStream(
                    stream,
                    null,
                    decodeOptions
                )
            }
            ?: throw IllegalStateException(
                "사진을 디코딩할 수 없습니다."
            )


    safePixelCount(
        decoded.width,
        decoded.height
    )


    val orientation =
        try {

            resolver
                .openInputStream(uri)
                ?.use { stream ->

                    ExifInterface(stream)
                        .getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                }
                ?: ExifInterface.ORIENTATION_NORMAL

        } catch (_: Exception) {

            // EXIF가 손상돼도 이미지 자체가 정상이라면 편집은 계속합니다.
            ExifInterface.ORIENTATION_NORMAL
        }


    val matrix = Matrix()


    when (orientation) {

        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
            matrix.setScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_180 -> {
            matrix.setRotate(180f)
        }

        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.setRotate(180f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_90 -> {
            matrix.setRotate(90f)
        }

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_270 -> {
            matrix.setRotate(-90f)
        }

        else -> {
            return decoded
        }
    }


    return try {

        val corrected =
            Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                matrix,
                true
            )

        if (corrected !== decoded) {
            decoded.recycle()
        }

        corrected

    } catch (e: Exception) {

        decoded.recycle()
        throw e
    }
}


private fun calculateSafeSampleSize(
    width: Int,
    height: Int
): Int {

    var sampleSize = 1

    while (true) {

        val sampledWidth =
            ((width.toLong() + sampleSize - 1L) / sampleSize)
                .coerceAtLeast(1L)

        val sampledHeight =
            ((height.toLong() + sampleSize - 1L) / sampleSize)
                .coerceAtLeast(1L)

        val sampledPixels =
            sampledWidth *
                    sampledHeight

        val withinPixelLimit =
            sampledPixels <= MAX_DECODE_PIXELS

        val withinDimensionLimit =
            sampledWidth <= MAX_DECODE_DIMENSION.toLong() &&
                    sampledHeight <= MAX_DECODE_DIMENSION.toLong()

        if (withinPixelLimit && withinDimensionLimit) {
            return sampleSize
        }

        if (sampleSize >= 128) {
            throw IllegalArgumentException(
                "이미지 해상도가 너무 큽니다."
            )
        }

        sampleSize *= 2
    }
}


private fun safePixelCount(
    width: Int,
    height: Int
): Int {

    if (width <= 0 || height <= 0) {
        throw IllegalArgumentException(
            "잘못된 이미지 크기입니다."
        )
    }

    val pixelCount =
        width.toLong() *
                height.toLong()

    if (pixelCount <= 0L || pixelCount > MAX_DECODE_PIXELS) {
        throw IllegalArgumentException(
            "처리 가능한 이미지 크기를 초과했습니다."
        )
    }

    if (pixelCount > Int.MAX_VALUE.toLong()) {
        throw IllegalArgumentException(
            "이미지 크기가 올바르지 않습니다."
        )
    }

    return pixelCount.toInt()
}


/*
 * =========================================================
 * Cartoon 강도
 * =========================================================
 */
fun blendCartoonStrength(
    original: Bitmap,
    cartoon: Bitmap,
    strength: Int
): Bitmap {

    if (original.isRecycled || cartoon.isRecycled) {
        throw IllegalStateException(
            "이미지 메모리가 이미 해제되었습니다."
        )
    }

    if (
        original.width != cartoon.width ||
        original.height != cartoon.height
    ) {
        throw IllegalArgumentException(
            "원본과 만화 이미지의 크기가 다릅니다."
        )
    }


    val width = original.width
    val height = original.height

    safePixelCount(
        width,
        height
    )


    val value =
        strength.coerceIn(
            0,
            100
        )


    if (value == 0) {

        return original.copy(
            Bitmap.Config.ARGB_8888,
            false
        ) ?: throw IllegalStateException(
            "원본 이미지를 복사할 수 없습니다."
        )
    }


    if (value == 100) {

        return cartoon.copy(
            Bitmap.Config.ARGB_8888,
            false
        ) ?: throw IllegalStateException(
            "만화 이미지를 복사할 수 없습니다."
        )
    }


    val result =
        Bitmap.createBitmap(
            width,
            height,
            Bitmap.Config.ARGB_8888
        )


    val originalRow =
        IntArray(width)

    val cartoonRow =
        IntArray(width)

    val resultRow =
        IntArray(width)


    val cartoonRatio =
        value /
                100f

    val originalRatio =
        1f -
                cartoonRatio


    for (y in 0 until height) {

        original.getPixels(
            originalRow,
            0,
            width,
            0,
            y,
            width,
            1
        )

        cartoon.getPixels(
            cartoonRow,
            0,
            width,
            0,
            y,
            width,
            1
        )


        for (x in 0 until width) {

            val originalColor =
                originalRow[x]

            val cartoonColor =
                cartoonRow[x]


            val alpha =
                (
                        Color.alpha(originalColor) *
                                originalRatio +
                                Color.alpha(cartoonColor) *
                                cartoonRatio
                        )
                    .roundToInt()
                    .coerceIn(
                        0,
                        255
                    )


            val red =
                (
                        Color.red(originalColor) *
                                originalRatio +
                                Color.red(cartoonColor) *
                                cartoonRatio
                        )
                    .roundToInt()
                    .coerceIn(
                        0,
                        255
                    )


            val green =
                (
                        Color.green(originalColor) *
                                originalRatio +
                                Color.green(cartoonColor) *
                                cartoonRatio
                        )
                    .roundToInt()
                    .coerceIn(
                        0,
                        255
                    )


            val blue =
                (
                        Color.blue(originalColor) *
                                originalRatio +
                                Color.blue(cartoonColor) *
                                cartoonRatio
                        )
                    .roundToInt()
                    .coerceIn(
                        0,
                        255
                    )


            resultRow[x] =
                Color.argb(
                    alpha,
                    red,
                    green,
                    blue
                )
        }


        result.setPixels(
            resultRow,
            0,
            width,
            0,
            y,
            width,
            1
        )
    }


    return result
}


/*
 * =========================================================
 * 저장
 * =========================================================
 */
fun saveBitmapToGallery(
    context: Context,
    bitmap: Bitmap
) {

    if (bitmap.isRecycled) {
        throw IllegalStateException(
            "저장할 이미지가 이미 해제되었습니다."
        )
    }


    val filename =
        "Cartoon_${
            System.currentTimeMillis()
        }.png"


    val values =
        ContentValues().apply {

            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                filename
            )

            put(
                MediaStore.Images.Media.MIME_TYPE,
                "image/png"
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {

                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/Cartoon"
                )

                put(
                    MediaStore.Images.Media.IS_PENDING,
                    1
                )
            }
        }


    val resolver =
        context.contentResolver


    val collection =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {

            MediaStore.Images.Media.getContentUri(
                MediaStore.VOLUME_EXTERNAL_PRIMARY
            )

        } else {

            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }


    val uri =
        resolver.insert(
            collection,
            values
        )
            ?: throw IllegalStateException(
                "저장 위치를 만들 수 없습니다."
            )


    var published = false

    try {

        resolver
            .openOutputStream(
                uri,
                "w"
            )
            ?.use { outputStream ->

                val success =
                    bitmap.compress(
                        Bitmap.CompressFormat.PNG,
                        100,
                        outputStream
                    )


                if (!success) {

                    throw IllegalStateException(
                        "PNG 저장에 실패했습니다."
                    )
                }

                outputStream.flush()
            }
            ?: throw IllegalStateException(
                "저장 파일을 열 수 없습니다."
            )


        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {

            val publishValues =
                ContentValues().apply {
                    put(
                        MediaStore.Images.Media.IS_PENDING,
                        0
                    )
                }

            val updatedRows =
                resolver.update(
                    uri,
                    publishValues,
                    null,
                    null
                )

            if (updatedRows <= 0) {
                throw IllegalStateException(
                    "저장 완료 처리에 실패했습니다."
                )
            }
        }

        published = true

    } finally {

        if (!published) {
            runCatching {
                resolver.delete(
                    uri,
                    null,
                    null
                )
            }
        }
    }
}
