package com.medconnect.visit.service;

import java.util.UUID;

/** A visit was saved or edited; the worker brings PDF, message and reminder in line with it. */
public record VisitCompletedEvent(UUID visitId, UUID clinicId) {}
