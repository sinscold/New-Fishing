package com.sinscold.newfishing.client;

import java.util.List;

/** СГЕНЕРИРОВАНО tools/gen_beetle_model.py из models-src/big_bug.bbmodel — не править руками. Размеры в пикселях (1/16 блока), текстура 32×32. */
final class BeetleModelData {
    private BeetleModelData() {}

    /** Куб: углы, точка поворота, поворот (градусы, порядок ZYX) и uv граней [север, восток, юг, запад, верх, низ] как [u1, v1, u2, v2]. */
    record Cube(float x1, float y1, float z1, float x2, float y2, float z2, float ox, float oy, float oz, float rx, float ry, float rz, float[][] uv) {}

    /** Кость: точка поворота, свои кубы и дочерние кости. */
    record Bone(String name, float px, float py, float pz, List<Cube> cubes, List<Bone> children) {}

    static final Bone BODY = new BeetleModelData.Bone("body", 0.0F, 1.0F, 0.0F,
            List.of(new BeetleModelData.Cube(-3.0F, 1.0F, -2.0F, 3.0F, 6.0F, 5.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, new float[][]{new float[]{7.0F, 7.0F, 13.0F, 12.0F}, new float[]{0.0F, 7.0F, 7.0F, 12.0F}, new float[]{20.0F, 7.0F, 26.0F, 12.0F}, new float[]{13.0F, 7.0F, 20.0F, 12.0F}, new float[]{13.0F, 7.0F, 7.0F, 0.0F}, new float[]{19.0F, 0.0F, 13.0F, 7.0F}}), new BeetleModelData.Cube(-2.0F, 1.0F, -4.0F, 2.0F, 5.0F, -2.0F, 0.0F, 1.0F, -9.0F, 0.0F, 0.0F, 0.0F, new float[][]{new float[]{2.0F, 14.0F, 6.0F, 18.0F}, new float[]{0.0F, 14.0F, 2.0F, 18.0F}, new float[]{8.0F, 14.0F, 12.0F, 18.0F}, new float[]{6.0F, 14.0F, 8.0F, 18.0F}, new float[]{6.0F, 14.0F, 2.0F, 12.0F}, new float[]{10.0F, 12.0F, 6.0F, 14.0F}})),
            List.of(new BeetleModelData.Bone("antennae", -0.5F, 1.0F, -10.0F,
                List.of(),
                List.of(new BeetleModelData.Bone("bone10", -0.5F, 1.0F, -10.0F,
                    List.of(new BeetleModelData.Cube(1.5F, 3.0F, -7.0F, 1.5F, 5.0F, -4.0F, -0.5F, 1.0F, -10.0F, 0.0F, 0.0F, 0.0F, new float[][]{new float[]{17.0F, 23.0F, 17.0F, 25.0F}, new float[]{14.0F, 23.0F, 17.0F, 25.0F}, new float[]{20.0F, 23.0F, 20.0F, 25.0F}, new float[]{17.0F, 23.0F, 20.0F, 25.0F}, new float[]{17.0F, 23.0F, 17.0F, 20.0F}, new float[]{17.0F, 20.0F, 17.0F, 23.0F}})),
                    List.of()),
                new BeetleModelData.Bone("bone11", -2.5F, 1.0F, -10.0F,
                    List.of(new BeetleModelData.Cube(-1.5F, 3.0F, -7.0F, -1.5F, 5.0F, -4.0F, -2.5F, 1.0F, -10.0F, 0.0F, 0.0F, 0.0F, new float[][]{new float[]{23.0F, 23.0F, 23.0F, 25.0F}, new float[]{20.0F, 23.0F, 23.0F, 25.0F}, new float[]{26.0F, 23.0F, 26.0F, 25.0F}, new float[]{23.0F, 23.0F, 26.0F, 25.0F}, new float[]{23.0F, 23.0F, 23.0F, 20.0F}, new float[]{23.0F, 20.0F, 23.0F, 23.0F}})),
                    List.of()))),
            new BeetleModelData.Bone("legs", -2.25F, 1.0F, -1.0F,
                List.of(),
                List.of(new BeetleModelData.Bone("right", -2.25F, 1.0F, -1.0F,
                    List.of(),
                    List.of(new BeetleModelData.Bone("bone2", -2.25F, 1.0F, -1.0F,
                        List.of(new BeetleModelData.Cube(-7.25F, 1.0F, -2.0F, -2.25F, 1.0F, 0.0F, -2.25F, 1.0F, -1.0F, -11.0F, -41.0F, 15.0F, new float[][]{new float[]{14.0F, 14.0F, 19.0F, 14.0F}, new float[]{12.0F, 14.0F, 14.0F, 14.0F}, new float[]{21.0F, 14.0F, 26.0F, 14.0F}, new float[]{19.0F, 14.0F, 21.0F, 14.0F}, new float[]{19.0F, 14.0F, 14.0F, 12.0F}, new float[]{24.0F, 12.0F, 19.0F, 14.0F}})),
                        List.of()),
                    new BeetleModelData.Bone("bone3", -2.25F, 1.0F, 1.0F,
                        List.of(new BeetleModelData.Cube(-7.25F, 1.0F, 0.0F, -2.25F, 1.0F, 2.0F, -2.25F, 1.0F, 1.0F, 2.0F, 10.0F, 11.0F, new float[][]{new float[]{14.0F, 18.0F, 19.0F, 18.0F}, new float[]{12.0F, 18.0F, 14.0F, 18.0F}, new float[]{21.0F, 18.0F, 26.0F, 18.0F}, new float[]{19.0F, 18.0F, 21.0F, 18.0F}, new float[]{19.0F, 18.0F, 14.0F, 16.0F}, new float[]{24.0F, 16.0F, 19.0F, 18.0F}})),
                        List.of()),
                    new BeetleModelData.Bone("bone4", -3.25F, 1.0F, 3.0F,
                        List.of(new BeetleModelData.Cube(-8.25F, 1.0F, 2.0F, -3.25F, 1.0F, 4.0F, -3.25F, 1.0F, 3.0F, 90.0F, 78.5F, 90.0F, new float[][]{new float[]{16.0F, 20.0F, 21.0F, 20.0F}, new float[]{14.0F, 20.0F, 16.0F, 20.0F}, new float[]{23.0F, 20.0F, 28.0F, 20.0F}, new float[]{21.0F, 20.0F, 23.0F, 20.0F}, new float[]{21.0F, 20.0F, 16.0F, 18.0F}, new float[]{26.0F, 18.0F, 21.0F, 20.0F}})),
                        List.of()))),
                new BeetleModelData.Bone("left", 2.0F, 1.0F, -0.75F,
                    List.of(),
                    List.of(new BeetleModelData.Bone("bone6", 2.0F, 1.0F, -0.75F,
                        List.of(new BeetleModelData.Cube(-3.0F, 1.0F, -1.75F, 2.0F, 1.0F, 0.25F, 2.0F, 1.0F, -0.75F, 11.0F, -131.0F, -15.0F, new float[][]{new float[]{14.0F, 16.0F, 19.0F, 16.0F}, new float[]{12.0F, 16.0F, 14.0F, 16.0F}, new float[]{21.0F, 16.0F, 26.0F, 16.0F}, new float[]{19.0F, 16.0F, 21.0F, 16.0F}, new float[]{19.0F, 16.0F, 14.0F, 14.0F}, new float[]{24.0F, 14.0F, 19.0F, 16.0F}})),
                        List.of()),
                    new BeetleModelData.Bone("bone7", 2.0F, 1.0F, 1.0F,
                        List.of(new BeetleModelData.Cube(-3.0F, 1.0F, 0.0F, 2.0F, 1.0F, 2.0F, 2.0F, 1.0F, 1.0F, 178.07302F, 9.81444F, 168.83454F, new float[][]{new float[]{2.0F, 20.0F, 7.0F, 20.0F}, new float[]{0.0F, 20.0F, 2.0F, 20.0F}, new float[]{9.0F, 20.0F, 14.0F, 20.0F}, new float[]{7.0F, 20.0F, 9.0F, 20.0F}, new float[]{7.0F, 20.0F, 2.0F, 18.0F}, new float[]{12.0F, 18.0F, 7.0F, 20.0F}})),
                        List.of()),
                    new BeetleModelData.Bone("bone8", 3.25F, 1.0F, 3.0F,
                        List.of(new BeetleModelData.Cube(-1.75F, 1.0F, 2.0F, 3.25F, 1.0F, 4.0F, 3.25F, 1.0F, 3.0F, 90.0F, 78.5F, 90.0F, new float[][]{new float[]{2.0F, 22.0F, 7.0F, 22.0F}, new float[]{0.0F, 22.0F, 2.0F, 22.0F}, new float[]{9.0F, 22.0F, 14.0F, 22.0F}, new float[]{7.0F, 22.0F, 9.0F, 22.0F}, new float[]{7.0F, 22.0F, 2.0F, 20.0F}, new float[]{12.0F, 20.0F, 7.0F, 22.0F}})),
                        List.of())))))));
}
