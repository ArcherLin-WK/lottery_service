package io.archer.lottery.util;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class Tuple<A, B> {
    private final A first;
    private final B second;
}
