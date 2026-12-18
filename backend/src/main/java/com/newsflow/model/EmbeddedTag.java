package com.newsflow.model;

import org.bson.types.ObjectId;

/**
 * Sous-document embarqué représentant un tag sur un article (pattern Extended Reference).
 */
public class EmbeddedTag {

    private ObjectId tagId;
    private String name;
    private String slug;

    public EmbeddedTag() {
    }

    public EmbeddedTag(ObjectId tagId, String name, String slug) {
        this.tagId = tagId;
        this.name = name;
        this.slug = slug;
    }

    public ObjectId getTagId() {
        return tagId;
    }

    public void setTagId(ObjectId tagId) {
        this.tagId = tagId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }
}
