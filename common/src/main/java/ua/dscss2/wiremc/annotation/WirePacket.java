package ua.dscss2.wiremc.annotation;

import ua.dscss2.wiremc.packet.PacketDirection;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Stable wire identity shared by client and server. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface WirePacket {
    String value();
    PacketDirection direction() default PacketDirection.BIDIRECTIONAL;
}
