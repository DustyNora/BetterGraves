package com.dustynora.bettergraves.tests;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import com.dustynora.bettergraves.util.ParsedDuration;

class ParsedDurationTest {
    @Test void parsesCompoundAndUnitDurations(){assertEquals(5_400_000L,ParsedDuration.parse("1h30m").getMillis());assertEquals(90_000L,ParsedDuration.parse("1m 30s").getMillis());assertEquals(604_800_000L,ParsedDuration.parse("1w").getMillis());}
    @Test void emptyValueDisablesDurationAndBareNumbersAreRejected(){assertEquals(0L,ParsedDuration.parse("").getMillis());assertThrows(IllegalArgumentException.class,()->ParsedDuration.parse("1800"));}
    @Test void rejectsMalformedAndOverflowingValues(){assertThrows(IllegalArgumentException.class,()->ParsedDuration.parse("1x"));assertThrows(ArithmeticException.class,()->ParsedDuration.parse("200000000000d"));}
}
