package com.nettakrim.panorandom;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jspecify.annotations.NonNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

public class PanoramaResourceLoader extends SimplePreparableReloadListener<Map<String,List<PanoramaResourceLoader.Image>>> implements PreparableReloadListener {
    public static final String resourceLocation = "textures/gui/title/background";

    @Override
    protected @NonNull Map<String,List<Image>> prepare(@NonNull ResourceManager manager, @NonNull ProfilerFiller profiler) {
        try {
            Image defaultOverlay = null;

            try {
                Optional<Resource> vanillaOverlay = Minecraft.getInstance().getVanillaPackResources().asResourceManager().getResource(Identifier.fromNamespaceAndPath("minecraft", resourceLocation + "/panorama_overlay.png"));
                if (vanillaOverlay.isPresent()) {
                    try (InputStream inputStream = vanillaOverlay.get().open()) {
                        defaultOverlay = new Image(inputStream.readAllBytes());
                    }
                }
            } catch (IOException error) {
                PanorandomClient.LOGGER.warn("Failed to load vanilla overlay: ", error);
            }

            // pack, path, namespace, images
            HashMap<String, HashMap<String, HashMap<String, List<IndexedImage>>>> panoramas = new HashMap<>();

            Set<String> vanillaFix = new HashSet<>();

            FileToIdConverter resourceFinder = new FileToIdConverter(resourceLocation, ".png");
            for (Map.Entry<Identifier, List<Resource>> identifierResourceEntry : resourceFinder.listMatchingResourceStacks(manager).entrySet()) {
                for (Resource resource : identifierResourceEntry.getValue()) {
                    String name = resourceFinder.fileToId(identifierResourceEntry.getKey()).getPath();

                    int length = name.length();
                    if (length <= 2) continue;

                    // for some reason the vanilla pack exists twice, once with server+client, and once with only client??
                    // see: FixedPathPackResources.pathsForType
                    // we want the second of these, it would seem
                    if (resource.sourcePackId().equals("vanilla")) {
                        if (vanillaFix.add(name)) {
                            continue;
                        }
                    }

                    int index;
                    String path;

                    if (name.endsWith("_overlay")) {
                        path = name.substring(0, length - 8);
                        index = 6;
                    } else {
                        path = name.substring(0, length - 2);
                        String id = name.substring(length - 2);
                        if (id.charAt(0) != '_' || id.charAt(1) < '0' || id.charAt(1) > '5') continue;
                        index = id.charAt(1) - '0';
                    }

                    try (InputStream stream = resource.open()) {
                        String source = resource.sourcePackId();
                        String namespace = identifierResourceEntry.getKey().getNamespace();
                        List<IndexedImage> images = panoramas.computeIfAbsent(source, _ -> new HashMap<>()).computeIfAbsent(path, _ -> new HashMap<>(1)).computeIfAbsent(namespace, _ -> new ArrayList<>(6));

                        images.add(new IndexedImage(new Image(stream.readAllBytes()), index));
                    } catch (IOException error) {
                        PanorandomClient.LOGGER.error("Failed to prepare image {} of panorama '{}': {}", index, name, error);
                    }
                }
            }

            Map<String, List<Image>> sortedSets = new HashMap<>();

            for (Map.Entry<String, HashMap<String, HashMap<String, List<IndexedImage>>>> pack : panoramas.entrySet()) {
                for (Map.Entry<String, HashMap<String, List<IndexedImage>>> path : pack.getValue().entrySet()) {
                    List<Image> lastList = null;
                    String lastNamespace = null;
                    boolean multiple = false;

                    for (Map.Entry<String, List<IndexedImage>> namespace : path.getValue().entrySet()) {
                        List<IndexedImage> sortedResources = namespace.getValue().stream().sorted(Comparator.comparingInt(IndexedImage::faceIndex)).toList();
                        int count = sortedResources.size();
                        // require 6 images, or 7 images and an overlay, but not 6 images including an overlay
                        if (count < 6 || count > 7 || sortedResources.get(5).faceIndex != 5) {
                            continue;
                        }

                        if (lastList != null) {
                            multiple = true;
                            sortedSets.put(pack.getKey()+"/"+lastNamespace+"//"+path.getKey(), lastList);
                        }

                        lastList = sortedResources.stream().map(IndexedImage::resource).toList();
                        lastNamespace = namespace.getKey();
                    }

                    // disambiguate with namespace only if needed
                    if (multiple) {
                        sortedSets.put(pack.getKey()+"/"+lastNamespace+"//"+path.getKey(), lastList);
                    } else if (lastList != null) {
                        sortedSets.put(pack.getKey()+"//"+path.getKey(), lastList);
                    }
                }
            }

            return sortedSets;
        } catch (Exception error) {
            PanorandomClient.LOGGER.error("Failed to prepare panorandom: ", error);
        }
        return Map.of();
    }

    private String replaceInvalidChars(String key) {
        StringBuilder builder = new StringBuilder(key.toLowerCase(Locale.ROOT));
        for (int i = 0; i < builder.length(); i++) {
            if (!Identifier.isAllowedInIdentifier(builder.charAt(i))) builder.setCharAt(i, '_');
        }
        return builder.toString();
    }

    private void clear() {
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        for (Identifier id : PanorandomClient.PANORAMAS) {
            textureManager.release(id);
            textureManager.release(id.withSuffix("_overlay"));
        }
        PanorandomClient.PANORAMAS.clear();
        PanorandomClient.ENABLED.clear();
    }

    @Override
    protected void apply(@NonNull Map<String,List<Image>> prepared, @NonNull ResourceManager manager, @NonNull ProfilerFiller profiler) {
        try {
            clear();
            for (Map.Entry<String,List<Image>> panoramaSet : prepared.entrySet()) {
                Identifier identifier = Identifier.fromNamespaceAndPath(PanorandomClient.MOD_ID, replaceInvalidChars(panoramaSet.getKey()));

                PanorandomClient.LOGGER.info("registering cubemap texture {}", identifier);
                List<Image> resources = panoramaSet.getValue();

                TextureManager textureManager = Minecraft.getInstance().getTextureManager();
                textureManager.registerProvider(identifier, new PanorandomCubemapTextureProvider(new PanorandomCubemapTextureProvider.CubemapImages(resources.get(0).toNativeImage(), resources.get(1).toNativeImage(), resources.get(2).toNativeImage(), resources.get(3).toNativeImage(), resources.get(4).toNativeImage(), resources.get(5).toNativeImage())));
                textureManager.getTexture(identifier);

                Identifier overlayId = identifier.withSuffix("_overlay");
                if (resources.size() == 7 && resources.get(6) != null) {
                    PanorandomClient.LOGGER.info("registering overlay texture {}", overlayId);
                    textureManager.registerProvider(overlayId, new ExternalTextureProvider(TextureResources.from2dImage(overlayId::toString, resources.get(6).toNativeImage())));
                }
                PanorandomClient.PANORAMAS.add(identifier);
            }

            Collections.sort(PanorandomClient.PANORAMAS);
            PanorandomClient.ENABLED.addAll(PanorandomClient.PANORAMAS);
            PanorandomClient.ENABLED.removeIf(PanorandomClient.DISABLED::contains);
            PanorandomClient.randomisePanorama();
        } catch (Exception error) {
            PanorandomClient.LOGGER.error("Failed to apply panorandom: ", error);
        }
    }

    private record IndexedImage(Image resource, int faceIndex) {}

    public record Image(byte[] data) {
        public NativeImage toNativeImage() throws IOException {
            try (ByteArrayInputStream in = new ByteArrayInputStream(data)) {
                return NativeImage.read(in);
            }
        }
    }
}
