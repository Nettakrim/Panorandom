package com.nettakrim.panorandom;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import net.minecraft.client.renderer.texture.CubemapTextureProvider;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.NonNull;

public class PanorandomCubemapTextureProvider extends CubemapTextureProvider {
    private final CubemapImages resources;

    public PanorandomCubemapTextureProvider(CubemapImages resources) {
        super();
        this.resources = resources;
    }

    public @NonNull TextureContents prepareState(final @NonNull ResourceManager resourceManager, final @NonNull Identifier identifier) throws IOException {
        // cubemap texture order: 1, 3, 5, 4, 0, 2
        NativeImage face = this.resources.img1(); // dont try-with-resources this
        int width = face.getWidth();
        int height = face.getHeight();
        NativeImage nativeImage = new NativeImage(width, height * 6, false);
        face.copyRect(nativeImage, 0, 0, 0, 0, width, height, false, true);

        copyFace(nativeImage, this.resources.img3(), 1, width, height, identifier);
        copyFace(nativeImage, this.resources.img5(), 2, width, height, identifier);
        copyFace(nativeImage, this.resources.img4(), 3, width, height, identifier);
        copyFace(nativeImage, this.resources.img0(), 4, width, height, identifier);
        copyFace(nativeImage, this.resources.img2(), 5, width, height, identifier);

        return new TextureContents(nativeImage, new TextureMetadataSection(true, false, MipmapStrategy.AUTO, 0f));
    }

    private void copyFace(NativeImage nativeImage, NativeImage face, int index, int width, int height, Identifier identifier) throws IOException {
        if (face.getWidth() != width || face.getHeight() != height) throw new IOException("Image dimensions of cubemap '" + identifier + "' sides do not match: part 0 is " + width + "x" + height + ", but part " + index + " is " + face.getWidth() + "x" + face.getHeight());
        face.copyRect(nativeImage, 0, 0, 0, index * height, width, height, false, true);
    }
    
    public record CubemapImages(NativeImage img0, NativeImage img1, NativeImage img2, NativeImage img3, NativeImage img4, NativeImage img5) {}
}
