# Android viewport and input-coordinate contract

The original logical game surface remains 800×445. Android view dimensions are runtime values and must never be substituted for logical game coordinates.

The platform-independent viewport package calculates a centered, aspect-preserving fit transform. Touch coordinates arriving in Android view pixels must pass through ViewToLogical before any game control hit test. Points in letterbox bars are rejected. Drawing and hit testing therefore share the same scale and offsets.

This transform does not define or invent any Delphi control anchor, WIL sprite origin, frame dimensions, or hot rectangle. Those values remain sourced from the original client/resource evidence and are applied only after conversion to logical coordinates.
