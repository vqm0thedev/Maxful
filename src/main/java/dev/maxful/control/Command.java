package dev.maxful.control;

import java.util.List;

public record Command(String name, List<String> args) {}
