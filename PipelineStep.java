/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */

/**
 *
 * @author larry
 */
package com.tsc.mediamagicmasher;

public class PipelineStep {
    public final String id;
    public final String name;
    public final String description;
    public boolean enabled;
    public final String scriptFileName;
    public final String defaultTemplate;

    public PipelineStep(
            String id,
            String name,
            String description,
            boolean enabled,
            String scriptFileName,
            String defaultTemplate) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.enabled = enabled;
        this.scriptFileName = scriptFileName;
        this.defaultTemplate = defaultTemplate;
    }

    @Override
    public String toString() {
        return name;
    }
}

