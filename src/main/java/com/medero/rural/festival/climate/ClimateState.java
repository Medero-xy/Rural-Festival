package com.medero.rural.festival.climate;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** O que o servidor envia ao jogador: a semente do clima e o clima forçado por comando (ou AUTO). */
public record ClimateState(int seed, int forced) {

    public static final int AUTO = -1;

    public static final StreamCodec<ByteBuf, ClimateState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, ClimateState::seed,
            ByteBufCodecs.INT, ClimateState::forced,
            ClimateState::new
    );
}
