package com.mnjlabs.zoheret.domain;

import jakarta.persistence.Embeddable;

/** What a cleaning lady charges in one city, in whole shekels. */
@Embeddable
public record CityPrice(String cityCode, int pricePerHour, int transportPrice) {
}
