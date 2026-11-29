package dev.debug4j.mixin;

import dev.debug4j.util.ClientStats;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes the client connection. Only packet class names and rates are kept;
 * payloads are never inspected or modified.
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
	@Inject(method = "channelActive", at = @At("HEAD"))
	private void debug4j$channelActive(ChannelHandlerContext ctx, CallbackInfo ci) {
		ClientStats.get().setConnection((Connection) (Object) this, ctx.channel());
	}

	@Inject(method = "channelInactive", at = @At("HEAD"))
	private void debug4j$channelInactive(ChannelHandlerContext ctx, CallbackInfo ci) {
		ClientStats.get().clearConnection();
	}

	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
	private void debug4j$read(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		ClientStats.get().onPacket(true, packet);
	}

	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
	private void debug4j$send(Packet<?> packet, CallbackInfo ci) {
		ClientStats.get().onPacket(false, packet);
	}
}
