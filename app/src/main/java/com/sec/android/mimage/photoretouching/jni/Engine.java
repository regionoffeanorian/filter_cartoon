package com.sec.android.mimage.photoretouching.jni;

import android.graphics.Rect;

public final class Engine {

    private static final long MAX_NATIVE_PIXELS = 8_000_000L;

    /*
     * libphotoeditorEngine.so 분석 결과
     * applyCartoonizePartial 정상 성공 반환값
     */
    private static final int NATIVE_SUCCESS = 0xA000;

    static {
        System.loadLibrary("omp");
        System.loadLibrary("photoeditorEngine");
    }

    private Engine() {
        // 인스턴스 생성 방지
    }

    /*
     * 실제 .so와 연결되는 함수.
     *
     * 함수 이름을 변경하면 기존 libphotoeditorEngine.so와
     * JNI 연결이 끊어지므로 이름은 그대로 유지해야 합니다.
     */
    private static native int applyCartoonizePartial(
            int[] input,
            int[] output,
            int width,
            int height,
            Rect rect
    );


    /*
     * 애플리케이션에서는 반드시 이 함수를 사용합니다.
     */
    public static int applyCartoonizePartialSafe(
            int[] input,
            int[] output,
            int width,
            int height,
            Rect rect
    ) {

        if (input == null) {
            throw new IllegalArgumentException(
                    "입력 이미지 배열이 없습니다."
            );
        }

        if (output == null) {
            throw new IllegalArgumentException(
                    "출력 이미지 배열이 없습니다."
            );
        }

        if (rect == null) {
            throw new IllegalArgumentException(
                    "처리 영역이 없습니다."
            );
        }

        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "잘못된 이미지 크기입니다."
            );
        }

        long pixelCount =
                (long) width * (long) height;

        if (pixelCount <= 0L ||
                pixelCount > MAX_NATIVE_PIXELS) {

            throw new IllegalArgumentException(
                    "처리 가능한 이미지 크기를 초과했습니다."
            );
        }

        if (pixelCount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "이미지 크기가 너무 큽니다."
            );
        }

        int requiredPixels =
                (int) pixelCount;

        /*
         * 핵심 보안 검사
         *
         * 네이티브 라이브러리는 Java 배열의 실제 길이를
         * 확인하지 않으므로 여기서 반드시 검사합니다.
         */
        if (input.length < requiredPixels) {
            throw new IllegalArgumentException(
                    "입력 이미지 배열의 크기가 올바르지 않습니다."
            );
        }

        if (output.length < requiredPixels) {
            throw new IllegalArgumentException(
                    "출력 이미지 배열의 크기가 올바르지 않습니다."
            );
        }

        /*
         * libphotoeditorEngine.so는 Rect의
         * left / right / top / bottom 값을 직접 읽습니다.
         */
        if (rect.left < 0 ||
                rect.top < 0 ||
                rect.right < rect.left ||
                rect.bottom < rect.top ||
                rect.right >= width ||
                rect.bottom >= height) {

            throw new IllegalArgumentException(
                    "이미지 처리 영역이 올바르지 않습니다."
            );
        }

        int result =
                applyCartoonizePartial(
                        input,
                        output,
                        width,
                        height,
                        rect
                );

        /*
         * 역어셈블 결과 성공 경로의 반환값은 0xA000입니다.
         */
        if (result != NATIVE_SUCCESS) {

            throw new IllegalStateException(
                    "만화 효과 처리에 실패했습니다. 코드: "
                            + result
            );
        }

        return result;
    }
}